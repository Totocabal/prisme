using System.Collections.Concurrent;
using System.Globalization;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using Jellyfin.Data.Enums;
using Jellyfin.Database.Implementations.Entities;
using Jellyfin.Database.Implementations.Enums;
using Jellyfin.Plugin.PrismeMetadata.Sources;
using MediaBrowser.Common.Configuration;
using MediaBrowser.Controller.Entities;
using MediaBrowser.Controller.Entities.Movies;
using MediaBrowser.Controller.Entities.TV;
using MediaBrowser.Controller.Library;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Recommendations;

/// <summary>Un titre de la bibliothèque et la raison courte donnée par Gemini.</summary>
public sealed record Pick(Guid Id, string Reason);

/// <summary>
/// « Pour toi » et « Dans le même esprit ». La clé Gemini reste ici : les applis ne reçoivent que des identifiants.
/// Gemini ne choisit que parmi les titres visibles par l'utilisateur, et chaque réponse est vérifiée.
/// </summary>
public sealed class RecommendationService(
    ILibraryManager libraryManager,
    IUserDataManager userDataManager,
    IApplicationPaths paths,
    GeminiClient gemini,
    ILogger<RecommendationService> logger)
{
    private static readonly TimeSpan ForYouLifetime = TimeSpan.FromHours(12);
    private static readonly TimeSpan SimilarLifetime = TimeSpan.FromDays(30);

    /// <summary>Après un échec (quota, réseau), ne pas rappeler Gemini à chaque ouverture d'écran.</summary>
    private static readonly TimeSpan RetryDelay = TimeSpan.FromMinutes(10);

    private readonly RecommendationCache _cache = new(Path.Combine(paths.CachePath, "prisme", "recommandations.json"), logger);
    private readonly ConcurrentDictionary<string, Lazy<Task<IReadOnlyList<Pick>>>> _running = new();
    private readonly ConcurrentDictionary<string, DateTime> _failures = new();

    public static bool Available => Plugin.Instance?.Configuration is { EnableRecommendations: true } config
        && !string.IsNullOrWhiteSpace(config.GeminiApiKey);

    /// <summary>Nombre de résultats gardés en cache, pour l'administration.</summary>
    public int CachedCount => _cache.Count;

    /// <summary>Oublie tous les résultats : les prochaines demandes interrogent de nouveau Gemini.</summary>
    public void ClearCache()
    {
        _cache.Clear();
        _failures.Clear();
    }

    public async Task<IReadOnlyList<Pick>> ForYouAsync(User user, IReadOnlyCollection<Guid> libraries, BaseItemKind[] types, CancellationToken ct)
    {
        var roots = Roots(user, libraries);
        if (!Available || roots.Count == 0)
        {
            return [];
        }

        var movies = History(user, BaseItemKind.Movie, 40);
        var episodes = History(user, BaseItemKind.Episode, 200);
        var favorites = libraryManager.GetItemList(new InternalItemsQuery(user)
        {
            IncludeItemTypes = [BaseItemKind.Movie, BaseItemKind.Series], IsFavorite = true, Recursive = true, Limit = 40,
            OrderBy = [(ItemSortBy.SortName, SortOrder.Ascending)],
        });
        var key = Key("foryou", user.Id, types, libraries);
        // Un titre vu ou un nouveau favori change les goûts : le résultat précédent ne vaut plus.
        var signature = Hash(movies.Take(10).Concat(episodes.Take(10)).Concat(favorites).Select(i => i.Id.ToString("N")));

        if (_cache.Get(key, signature, ForYouLifetime) is { } known)
        {
            var still = Visible(user, known).Where(p => !IsPlayed(user, p.Id)).ToList();
            if (still.Count >= 4)
            {
                return still;
            }
        }

        return await RunOnce(key, ct, async () =>
        {
            var candidates = Catalog(user, roots, types, 800, unplayedOnly: true);
            if (candidates.Count == 0)
            {
                return [];
            }

            var now = DateTime.Now;
            var french = CultureInfo.GetCultureInfo("fr-FR");
            var prompt = new StringBuilder()
                .AppendLine("Tu es le moteur de recommandation d'une médiathèque personnelle (une seule personne).")
                .AppendLine("Choisis 12 titres dans le CATALOGUE ci-dessous qui correspondent le mieux à ses goûts.")
                .AppendLine(french, $"Varie les genres. Tiens compte du moment : {now.ToString("dddd", french)}, {now.Hour} h (soir de semaine = plutôt plus court ou léger).")
                .AppendLine("Un titre abandonné tôt est un signal négatif.")
                .AppendLine()
                .AppendLine("FILMS VUS RÉCEMMENT :");
            AppendTitles(prompt, movies);
            prompt.AppendLine("SÉRIES REGARDÉES (nombre d'épisodes vus récemment) :");
            foreach (var series in episodes.OfType<Episode>().Where(e => !string.IsNullOrEmpty(e.SeriesName))
                         .GroupBy(e => e.SeriesName).OrderByDescending(g => g.Count()).Take(20))
            {
                prompt.AppendLine(french, $"- {series.Key} : {series.Count()}");
            }

            prompt.AppendLine("FAVORIS :");
            AppendTitles(prompt, favorites);
            prompt.AppendLine("EN COURS OU ABANDONNÉS :");
            foreach (var item in InProgress(user))
            {
                var position = userDataManager.GetUserData(user, item)?.PlaybackPositionTicks ?? 0;
                var percent = item.RunTimeTicks is > 0 ? 100 * position / item.RunTimeTicks.Value : 0;
                prompt.AppendLine(french, $"- {(item is Episode e ? e.SeriesName : item.Name)} : arrêté à {percent} %");
            }

            AppendCatalog(prompt.AppendLine(), candidates);
            return await AskAsync(key, signature, prompt, candidates, ForYouLifetime).ConfigureAwait(false);
        }).ConfigureAwait(false);
    }

    public async Task<IReadOnlyList<Pick>> SimilarAsync(User user, Movie movie, IReadOnlyCollection<Guid> libraries, CancellationToken ct)
    {
        var roots = Roots(user, libraries);
        if (!Available || (libraries.Count > 0 && roots.Count == 0))
        {
            return [];
        }

        // Même résultat pour tous les comptes, sauf limite d'âge différente : le catalogue proposé n'est alors pas le même.
        var key = Key("similar", movie.Id, [user.MaxParentalRatingScore ?? -1], libraries);
        if (_cache.Get(key, string.Empty, SimilarLifetime) is { } known && Visible(user, known) is { Count: > 0 } visible)
        {
            return visible;
        }

        var picks = await RunOnce(key, ct, async () =>
        {
            var candidates = Catalog(user, roots, [BaseItemKind.Movie], 901, unplayedOnly: false)
                .Where(i => i.Id != movie.Id).Take(900).ToList();
            if (candidates.Count == 0)
            {
                return [];
            }

            var prompt = new StringBuilder()
                .AppendLine("Choisis 10 films du CATALOGUE ci-dessous qui sont dans le même esprit que ce film :")
                .AppendLine(CultureInfo.InvariantCulture, $"- {Describe(movie)}");
            var directors = libraryManager.GetPeople(movie).Where(p => p.Type == PersonKind.Director).Select(p => p.Name).ToList();
            if (directors.Count > 0)
            {
                prompt.AppendLine(CultureInfo.InvariantCulture, $"- Réalisation : {string.Join(", ", directors)}");
            }

            if (!string.IsNullOrWhiteSpace(movie.Overview))
            {
                prompt.AppendLine(CultureInfo.InvariantCulture, $"- Résumé : {movie.Overview[..Math.Min(600, movie.Overview.Length)]}");
            }

            prompt.AppendLine("Juge sur l'ambiance, le ton, le thème, le réalisateur et l'époque, pas seulement le genre.").AppendLine();
            AppendCatalog(prompt, candidates);
            return await AskAsync(key, string.Empty, prompt, candidates, SimilarLifetime).ConfigureAwait(false);
        }).ConfigureAwait(false);

        // Le calcul a pu être lancé par un autre compte : ne montrer que ce que celui-ci a le droit de voir.
        return Visible(user, picks);
    }

    // ---------- Bibliothèque ----------

    private List<Folder> Roots(User user, IEnumerable<Guid> ids) =>
        ids.Distinct().Select(id => libraryManager.GetItemById<BaseItem>(id, user)).OfType<Folder>().ToList();

    private IReadOnlyList<BaseItem> History(User user, BaseItemKind type, int limit) =>
        libraryManager.GetItemList(new InternalItemsQuery(user)
        {
            IncludeItemTypes = [type], IsPlayed = true, Recursive = true, Limit = limit,
            OrderBy = [(ItemSortBy.DatePlayed, SortOrder.Descending)],
        });

    private IReadOnlyList<BaseItem> InProgress(User user) =>
        libraryManager.GetItemList(new InternalItemsQuery(user)
        {
            IncludeItemTypes = [BaseItemKind.Movie, BaseItemKind.Episode], IsResumable = true, Recursive = true, Limit = 20,
            OrderBy = [(ItemSortBy.DatePlayed, SortOrder.Descending)],
        });

    private List<BaseItem> Catalog(User user, List<Folder> roots, BaseItemKind[] types, int limit, bool unplayedOnly)
    {
        InternalItemsQuery Query() => new(user)
        {
            IncludeItemTypes = types, IsPlayed = unplayedOnly ? false : null, IsVirtualItem = false, Recursive = true, Limit = limit,
            OrderBy = [(ItemSortBy.DateCreated, SortOrder.Descending)],
        };
        var items = roots.Count == 0 ? libraryManager.GetItemList(Query()) : roots.SelectMany(root => root.GetItems(Query()).Items);
        return items.DistinctBy(i => i.Id).Take(limit).ToList();
    }

    private List<Pick> Visible(User user, IEnumerable<Pick> picks) =>
        picks.Where(p => libraryManager.GetItemById<BaseItem>(p.Id, user) is not null).ToList();

    private bool IsPlayed(User user, Guid id) =>
        libraryManager.GetItemById(id) is { } item && item.IsPlayed(user, null);

    // ---------- Gemini ----------

    /// <summary>
    /// Un seul calcul à la fois par résultat. Il continue si l'écran qui l'a demandé est quitté :
    /// la réponse déjà payée servira à la prochaine ouverture.
    /// </summary>
    private async Task<IReadOnlyList<Pick>> RunOnce(string key, CancellationToken ct, Func<Task<IReadOnlyList<Pick>>> compute)
    {
        if (_failures.TryGetValue(key, out var failed) && DateTime.UtcNow - failed < RetryDelay)
        {
            return [];
        }

        var task = _running.GetOrAdd(key, _ => new Lazy<Task<IReadOnlyList<Pick>>>(() => Task.Run(async () =>
        {
            try
            {
                return await compute().ConfigureAwait(false);
            }
            catch (Exception e)
            {
                logger.LogWarning(e, "Prisme : recommandations impossibles");
                _failures[key] = DateTime.UtcNow;
                return [];
            }
            finally
            {
                _running.TryRemove(key, out var _);
            }
        }))).Value;
        return await task.WaitAsync(ct).ConfigureAwait(false);
    }

    private async Task<IReadOnlyList<Pick>> AskAsync(string key, string signature, StringBuilder prompt, List<BaseItem> candidates, TimeSpan lifetime)
    {
        prompt.AppendLine()
            .AppendLine("Réponds uniquement en JSON : {\"choix\": [{\"id\": \"c12\", \"raison\": \"...\"}]}.")
            .AppendLine("La raison est en français, 35 caractères maximum, concrète (ex. « Parce que tu as aimé Heat »).")
            .AppendLine("N'utilise que des id présents dans le CATALOGUE.");
        var config = Plugin.Instance!.Configuration;
        using var answer = await gemini.GenerateJsonAsync(config.GeminiApiKey, config.GeminiModel, prompt.ToString(), CancellationToken.None, 0.6)
            .ConfigureAwait(false);
        var picks = answer is null ? [] : Validate(answer.RootElement, candidates.Select(c => c.Id).ToList());
        if (picks.Count == 0)
        {
            _failures[key] = DateTime.UtcNow;
            return [];
        }

        _failures.TryRemove(key, out _);
        _cache.Set(key, signature, picks, lifetime);
        logger.LogInformation("Prisme : {Count} recommandation(s) calculée(s)", picks.Count);
        return picks;
    }

    /// <summary>Ignore tout identifiant inventé, en double ou mal formé.</summary>
    internal static List<Pick> Validate(JsonElement answer, IReadOnlyList<Guid> candidates)
    {
        if (answer.ValueKind != JsonValueKind.Object || !answer.TryGetProperty("choix", out var list) || list.ValueKind != JsonValueKind.Array)
        {
            return [];
        }

        var picks = new List<Pick>();
        foreach (var entry in list.EnumerateArray())
        {
            if (entry.ValueKind != JsonValueKind.Object || !entry.TryGetProperty("id", out var id) || id.ValueKind != JsonValueKind.String ||
                !int.TryParse(id.GetString()!.TrimStart('c'), NumberStyles.None, CultureInfo.InvariantCulture, out var index) ||
                index >= candidates.Count)
            {
                continue;
            }

            var reason = entry.TryGetProperty("raison", out var r) && r.ValueKind == JsonValueKind.String ? r.GetString()!.Trim() : string.Empty;
            picks.Add(new Pick(candidates[index], reason.Length > 48 ? reason[..48] : reason));
        }

        return picks.DistinctBy(p => p.Id).ToList();
    }

    private static void AppendTitles(StringBuilder prompt, IEnumerable<BaseItem> items)
    {
        foreach (var item in items)
        {
            prompt.AppendLine(CultureInfo.InvariantCulture, $"- {Describe(item)}");
        }
    }

    /// <summary>Identifiants courts (c0, c1…) : beaucoup moins de texte envoyé qu'avec les identifiants Jellyfin.</summary>
    private static void AppendCatalog(StringBuilder prompt, List<BaseItem> candidates)
    {
        prompt.AppendLine("CATALOGUE (id | titre | type | genres) :");
        for (var i = 0; i < candidates.Count; i++)
        {
            var item = candidates[i];
            prompt.AppendLine(CultureInfo.InvariantCulture,
                $"c{i} | {Describe(item)} | {(item is Series ? "Série" : "Film")} | {string.Join(", ", item.Genres.Take(3))}");
        }
    }

    private static string Describe(BaseItem item) => item.ProductionYear is { } year ? $"{item.Name} ({year})" : item.Name;

    private static string Key<T>(string kind, Guid id, IEnumerable<T> variant, IEnumerable<Guid> libraries) =>
        $"{kind}|{id:N}|{string.Join(',', variant)}|{Hash(libraries.Select(l => l.ToString("N")).Order())}";

    private static string Hash(IEnumerable<string> values) =>
        Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(string.Join(',', values))))[..16];
}
