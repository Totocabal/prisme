using System.Globalization;
using System.Text.Json;
using Jellyfin.Data.Enums;
using Jellyfin.Plugin.PrismeMetadata.Providers;
using Jellyfin.Plugin.PrismeMetadata.Sources;
using MediaBrowser.Common.Configuration;
using MediaBrowser.Controller.Entities;
using MediaBrowser.Controller.Entities.Movies;
using MediaBrowser.Controller.Entities.TV;
using MediaBrowser.Controller.Library;
using MediaBrowser.Controller.Providers;
using MediaBrowser.Model.Entities;
using MediaBrowser.Model.IO;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Identification;

/// <summary>Ce que le serveur sait du fichier : titres lus dans son nom, année, durée, nombre d'épisodes.</summary>
public sealed record LocalFacts(string Kind, string FileName, IReadOnlyList<string> Queries, int? Year, int? RuntimeMinutes, int? EpisodeCount);

/// <summary>Un film ou une série TMDb proposé, avec sa note de correspondance (0 à 100) et ce qui la justifie.</summary>
public sealed record Proposal(
    string Kind, int TmdbId, string Name, string? OriginalName, int? Year, int? RuntimeMinutes, int? EpisodeCount,
    string? Overview, string? PosterUrl, string? ImdbId, int Score, string Reason);

/// <summary>Titre dont l'identification est douteuse : les propositions attendent le choix d'un administrateur.</summary>
public sealed record DoubtfulTitle(
    Guid ItemId, string Kind, string Name, string FileName, int? Year, int? RuntimeMinutes, int? EpisodeCount,
    int? CurrentTmdbId, string Reason, IReadOnlyList<Proposal> Proposals, DateTime CheckedAt);

/// <summary>
/// Retrouve le film ou la série d'un fichier d'après son nom et sa durée. Sûr de lui, il pose l'identifiant TMDb et
/// Jellyfin reprend la fiche et les images ; dans le doute, il garde plusieurs propositions à départager.
/// </summary>
public sealed class TitleIdentifier(
    TmdbMatchClient tmdb,
    ILibraryManager library,
    IProviderManager providers,
    IFileSystem fileSystem,
    IApplicationPaths paths,
    ILogger<TitleIdentifier> logger)
{
    /// <summary>
    /// Identifiant interne : « 123 » numéro TMDb vérifié par Prisme, « !123 » choisi par un administrateur (jamais remis en cause),
    /// « skip » pour un titre sans fiche que l'administrateur laisse tel quel.
    /// </summary>
    public const string MarkerKey = "PrismeIdent";

    private const string Skip = "skip";
    private const string Chosen = "!";

    /// <summary>Note minimale pour identifier sans demander, et écart minimal avec la deuxième proposition.</summary>
    private const int SureScore = 75;
    private const int SureMargin = 12;

    /// <summary>Note en dessous de laquelle une identification déjà posée par Jellyfin devient douteuse.</summary>
    private const int TrustedScore = 60;

    private readonly IdentificationStore _store = new(Path.Combine(paths.CachePath, "prisme", "identification.json"), logger);

    private static Configuration.PluginConfiguration? Config =>
        Plugin.Instance?.Configuration is { TmdbApiKey: { Length: > 0 } } config ? config : null;

    public bool Available => Config is not null;

    public IReadOnlyList<DoubtfulTitle> Doubtful
    {
        get
        {
            // Un titre supprimé ou identifié depuis (par « Identifier » de Jellyfin) quitte la liste.
            var all = _store.All();
            foreach (var entry in all)
            {
                if (library.GetItemById(entry.ItemId) is not { } item || IsSettled(item))
                {
                    _store.Remove(entry.ItemId);
                }
            }

            return _store.All().OrderBy(e => e.Name, StringComparer.Create(CultureInfo.GetCultureInfo("fr"), true)).ToList();
        }
    }

    /// <summary>Déjà vérifié : rien à refaire tant que l'identifiant TMDb ne change pas.</summary>
    public static bool IsSettled(BaseItem item) =>
        item.GetProviderId(MarkerKey) is { } marker
        && (marker == Skip || marker.TrimStart('!') == item.GetProviderId(MetadataProvider.Tmdb));

    /// <summary>Identification voulue par un administrateur : Prisme ne la vérifie plus.</summary>
    private static bool IsChosen(BaseItem item) =>
        item.GetProviderId(MarkerKey) is { } marker
        && (marker == Skip || marker == Chosen + item.GetProviderId(MetadataProvider.Tmdb));

    /// <summary>
    /// Pendant une actualisation, après les sources de Jellyfin : identifie un titre inconnu ou vérifie celui que TMDb a choisi.
    /// Renvoie vrai si l'élément a changé (identifiant posé ou marqué vérifié).
    /// </summary>
    public async Task<bool> CheckAsync(BaseItem item, MetadataRefreshOptions? options, CancellationToken ct)
    {
        if (Config is not { } config || !config.AutoIdentify || item.IsLocked || item is not (Movie or Series))
        {
            return false;
        }

        // Film rattaché à une série TMDb par l'administrateur : son identification est voulue.
        if (item is Movie && TmdbSeriesForMovies.IdOf(item) is not null)
        {
            return false;
        }

        var current = CurrentId(item);
        // Choix fait dans « Identifier » : on le respecte et on ne le vérifiera plus.
        if (options?.SearchResult is not null && current is not null)
        {
            _store.Remove(item.Id);
            return MarkSettled(item, Chosen + current.Value.ToString(CultureInfo.InvariantCulture));
        }

        if (IsChosen(item))
        {
            return false;
        }

        var manual = options is { IsAutomated: false } || options?.ReplaceAllMetadata == true;
        if (IsSettled(item) && !manual)
        {
            return false;
        }

        // Un doute déjà signalé n'est pas recalculé à chaque actualisation automatique : il attend l'administrateur.
        if (!manual && _store.Contains(item.Id))
        {
            return false;
        }

        var local = Describe(item);
        // Sans durée (épisodes pas encore lus, fichier illisible), une identification posée ne peut pas être vérifiée
        // et une série pas départagée : on attend, sans rien valider ni signaler.
        if (local.RuntimeMinutes is null && (item is Series || current is not null))
        {
            return false;
        }

        if (current is { } id)
        {
            var checkedCurrent = await ScoreOneAsync(local, id, config, ct).ConfigureAwait(false);
            if (checkedCurrent is null || checkedCurrent.Score >= TrustedScore)
            {
                _store.Remove(item.Id);
                return MarkSettled(item, id.ToString(CultureInfo.InvariantCulture));
            }
        }

        var proposals = await ProposeAsync(local, config, ct).ConfigureAwait(false);
        var best = proposals.FirstOrDefault();
        // L'identification actuelle sort en tête avec une bonne note : elle est confirmée.
        if (best is not null && best.TmdbId == current && best.Score >= TrustedScore)
        {
            _store.Remove(item.Id);
            return MarkSettled(item, best.TmdbId.ToString(CultureInfo.InvariantCulture));
        }

        if (current is null && IsSure(proposals))
        {
            logger.LogInformation("Prisme : « {File} » identifié comme {Name} ({Year}), note {Score}", local.FileName, best!.Name, best.Year, best.Score);
            await ApplyAsync(item, best, chosen: false, ct).ConfigureAwait(false);
            return true;
        }

        var reason = current is null
            ? proposals.Count == 0 ? "Aucun titre TMDb ne correspond au nom du fichier." : "Plusieurs titres sont possibles."
            : "L'identification actuelle ne correspond pas à la durée ou au nom du fichier.";
        _store.Set(new DoubtfulTitle(
            item.Id, local.Kind, item.Name, local.FileName, local.Year, local.RuntimeMinutes, local.EpisodeCount,
            current, reason, proposals.Take(5).ToList(), DateTime.UtcNow));
        logger.LogInformation("Prisme : identification douteuse pour « {File} » ({Count} proposition(s))", local.FileName, proposals.Count);
        // Une vérification plus ancienne ne vaut plus : sans cela, le titre quitterait aussitôt la liste.
        return item.ProviderIds.Remove(MarkerKey);
    }

    /// <summary>Propositions classées pour un élément, avec un titre saisi en plus (fenêtre « Identifier »).</summary>
    public async Task<IReadOnlyList<Proposal>> ProposeAsync(BaseItem? item, string kind, string? path, string? typedName, int? typedYear, CancellationToken ct)
    {
        if (Config is not { } config)
        {
            return [];
        }

        var local = item is not null ? Describe(item) : new LocalFacts(kind, Path.GetFileName(path ?? string.Empty), [], null, null, null);
        if (!string.IsNullOrWhiteSpace(typedName))
        {
            // Un titre tapé remplace ceux du nom du fichier : c'est lui que l'administrateur cherche.
            var (typed, year) = FileTitle.Clean(typedName);
            local = local with { Queries = [typed.Length > 0 ? typed : typedName.Trim()], Year = year ?? local.Year };
        }

        local = local with { Year = typedYear ?? local.Year };
        return await ProposeAsync(local, config, ct).ConfigureAwait(false);
    }

    /// <summary>Choix d'une proposition : pose les identifiants puis demande à Jellyfin de reprendre fiche et images.</summary>
    public async Task ApplyAsync(BaseItem item, Proposal choice, bool chosen, CancellationToken ct)
    {
        // Les identifiants d'une autre œuvre ramèneraient ses données à la prochaine actualisation.
        foreach (var key in new[]
        {
            nameof(MetadataProvider.Tmdb), nameof(MetadataProvider.Imdb), nameof(MetadataProvider.TmdbCollection),
            nameof(MetadataProvider.Tvdb), TmdbSeriesForMovies.ProviderKey,
        })
        {
            item.ProviderIds.Remove(key);
        }

        var id = choice.TmdbId.ToString(CultureInfo.InvariantCulture);
        item.SetProviderId(MetadataProvider.Tmdb, id);
        if (choice.ImdbId is not null)
        {
            item.SetProviderId(MetadataProvider.Imdb, choice.ImdbId);
        }

        item.SetProviderId(MarkerKey, chosen ? Chosen + id : id);
        _store.Remove(item.Id);
        await item.UpdateToRepositoryAsync(ItemUpdateType.MetadataEdit, ct).ConfigureAwait(false);
        providers.QueueRefresh(
            item.Id,
            new MetadataRefreshOptions(new DirectoryService(fileSystem))
            {
                MetadataRefreshMode = MetadataRefreshMode.FullRefresh,
                ImageRefreshMode = MetadataRefreshMode.FullRefresh,
                ReplaceAllMetadata = true,
                ReplaceAllImages = true,
            },
            RefreshPriority.High);
    }

    /// <summary>L'administrateur garde l'identification actuelle : le titre n'est plus signalé.</summary>
    public async Task DismissAsync(BaseItem item, CancellationToken ct)
    {
        item.SetProviderId(MarkerKey, CurrentId(item) is { } id ? Chosen + id.ToString(CultureInfo.InvariantCulture) : Skip);
        _store.Remove(item.Id);
        await item.UpdateToRepositoryAsync(ItemUpdateType.MetadataEdit, ct).ConfigureAwait(false);
    }

    /// <summary>Une proposition gardée pour cet élément, ou une proposition fraîche pour un numéro saisi.</summary>
    public async Task<Proposal?> FindProposalAsync(BaseItem item, int tmdbId, CancellationToken ct)
    {
        var kept = _store.Get(item.Id)?.Proposals.FirstOrDefault(p => p.TmdbId == tmdbId);
        if (kept is not null || Config is not { } config)
        {
            return kept;
        }

        return await ScoreOneAsync(Describe(item), tmdbId, config, ct).ConfigureAwait(false);
    }

    public static bool IsSure(IReadOnlyList<Proposal> proposals) =>
        proposals.Count > 0 && proposals[0].Score >= SureScore
        && (proposals.Count == 1 || proposals[0].Score - proposals[1].Score >= SureMargin);

    public LocalFacts Describe(BaseItem item)
    {
        var isSeries = item is Series;
        var guess = FileTitle.Guess(item.Path, isSeries, CurrentId(item) is null ? item.Name : null);
        // Sans identifiant, l'année de Jellyfin vient du nom du fichier ; avec, elle peut venir d'une mauvaise fiche.
        var year = guess.Year ?? (CurrentId(item) is null ? item.ProductionYear : null);
        var fileName = Path.GetFileName((item.Path ?? item.Name ?? string.Empty).TrimEnd('/', '\\'));
        if (!isSeries)
        {
            return new LocalFacts("movie", fileName, guess.Queries, year, Minutes(item.RunTimeTicks), null);
        }

        var episodes = library.GetItemList(new InternalItemsQuery
        {
            AncestorIds = [item.Id],
            IncludeItemTypes = [BaseItemKind.Episode],
            IsVirtualItem = false,
            Recursive = true,
        });
        var runtimes = episodes.Select(e => Minutes(e.RunTimeTicks)).OfType<int>().Order().ToList();
        int? median = runtimes.Count > 0 ? runtimes[runtimes.Count / 2] : null;
        return new LocalFacts("tv", fileName, guess.Queries, year, median, episodes.Count > 0 ? episodes.Count : null);
    }

    private async Task<IReadOnlyList<Proposal>> ProposeAsync(LocalFacts local, Configuration.PluginConfiguration config, CancellationToken ct)
    {
        if (local.Queries.Count == 0)
        {
            return [];
        }

        // Candidats de toutes les recherches, chacun avec sa meilleure ressemblance de titre.
        var found = new Dictionary<int, (TmdbCandidate Candidate, double Title)>();
        foreach (var query in local.Queries.Take(3))
        {
            var results = local.Year is null
                ? []
                : await tmdb.SearchAsync(local.Kind, query, local.Year, config.TmdbApiKey, config.Language, config.Country, ct).ConfigureAwait(false);
            if (results.Count < 3)
            {
                // L'année du fichier peut être fausse d'un an (sortie en salle ou en vidéo) : on cherche aussi sans elle.
                var wider = await tmdb.SearchAsync(local.Kind, query, null, config.TmdbApiKey, config.Language, config.Country, ct).ConfigureAwait(false);
                results = results.Concat(wider).ToList();
            }

            foreach (var candidate in results.Take(12))
            {
                var title = TitleScore(local, candidate);
                if (!found.TryGetValue(candidate.Id, out var known) || known.Title < title)
                {
                    found[candidate.Id] = (candidate, title);
                }
            }
        }

        // La durée ne figure pas dans la recherche : on ne la demande qu'aux six candidats les plus prometteurs.
        var shortlist = found.Values
            .OrderByDescending(f => (f.Title * 55) + YearPoints(local.Year, f.Candidate.Year))
            .ThenByDescending(f => f.Candidate.Popularity)
            .Take(6)
            .ToList();
        var details = await Task.WhenAll(shortlist.Select(f => tmdb.GetDetailsAsync(local.Kind, f.Candidate.Id, config.TmdbApiKey, ct))).ConfigureAwait(false);

        return shortlist
            .Select((f, index) => Score(local, f.Candidate, f.Title, details[index]))
            .OrderByDescending(p => p.Score)
            .ThenByDescending(p => found[p.TmdbId].Candidate.Popularity)
            .ToList();
    }

    private async Task<Proposal?> ScoreOneAsync(LocalFacts local, int id, Configuration.PluginConfiguration config, CancellationToken ct)
    {
        var candidate = await tmdb.GetCandidateAsync(local.Kind, id, config.TmdbApiKey, config.Language, config.Country, ct).ConfigureAwait(false);
        if (candidate is null)
        {
            return null;
        }

        var details = await tmdb.GetDetailsAsync(local.Kind, id, config.TmdbApiKey, ct).ConfigureAwait(false);
        return Score(local, candidate, TitleScore(local, candidate), details);
    }

    private static double TitleScore(LocalFacts local, TmdbCandidate candidate) =>
        local.Queries.Count == 0
            ? 0
            : local.Queries.Max(q => Math.Max(
                FileTitle.Similarity(q, candidate.Title),
                candidate.OriginalTitle is null ? 0 : FileTitle.Similarity(q, candidate.OriginalTitle)));

    /// <summary>
    /// Note sur 100 : titre (55), année (20) et durée (25). Une durée très différente retire des points :
    /// c'est le meilleur indice qu'un homonyme a été choisi.
    /// </summary>
    internal static Proposal Score(LocalFacts local, TmdbCandidate candidate, double title, TmdbMatchDetails? details)
    {
        var reasons = new List<string>();
        var points = title * 55;
        reasons.Add(title >= 0.99 ? "même titre" : title >= 0.75 ? "titre proche" : "titre différent");

        points += YearPoints(local.Year, candidate.Year);
        if (local.Year is { } year && candidate.Year is { } other)
        {
            reasons.Add(year == other ? $"même année ({other})" : $"année {other} (fichier {year})");
        }

        var runtime = details?.RuntimeMinutes;
        if (local.RuntimeMinutes is { } mine && runtime is { } theirs)
        {
            var gap = Math.Abs(mine - theirs);
            // Un épisode supporte moins d'écart qu'un film (génériques, version longue).
            var scale = local.Kind == "tv" ? 0.5 : 1.0;
            points += gap <= 3 * scale ? 25 : gap <= 6 * scale ? 18 : gap <= 12 * scale ? 8 : gap <= 20 * scale ? -5 : -25;
            var label = local.Kind == "tv" ? "épisodes de" : "durée";
            reasons.Add(gap <= 3 ? $"{label} {Duration(theirs)}" : $"{label} {Duration(theirs)} (fichier {Duration(mine)})");
        }
        else
        {
            points += 5;
        }

        // Plus d'épisodes chez soi que la série n'en compte : ce n'est probablement pas elle.
        if (local.EpisodeCount is { } count && details?.EpisodeCount is { } total && count > total + 2)
        {
            points -= 15;
            reasons.Add($"{total} épisodes sur TMDb, {count} ici");
        }

        var score = (int)Math.Round(Math.Clamp(points, 0, 100));
        return new Proposal(
            candidate.Kind, candidate.Id, candidate.Title, candidate.OriginalTitle, candidate.Year, runtime, details?.EpisodeCount,
            candidate.Overview, TmdbMatchClient.PosterUrl(candidate.PosterPath), details?.ImdbId, score,
            string.Join(", ", reasons));
    }

    private static double YearPoints(int? mine, int? theirs) => (mine, theirs) switch
    {
        ({ } a, { } b) when a == b => 20,
        ({ } a, { } b) when Math.Abs(a - b) == 1 => 12,
        ({ } a, { } b) when Math.Abs(a - b) <= 3 => 0,
        (not null, not null) => -25,
        _ => 6,
    };

    private static string Duration(int minutes) =>
        minutes >= 60 ? $"{minutes / 60} h {minutes % 60:00}" : $"{minutes} min";

    private static int? Minutes(long? ticks) =>
        ticks is > 0 ? (int)Math.Round(TimeSpan.FromTicks(ticks.Value).TotalMinutes) : null;

    private static int? CurrentId(BaseItem item) =>
        item.GetProviderId(MetadataProvider.Tmdb) is { } raw && int.TryParse(raw, NumberStyles.None, CultureInfo.InvariantCulture, out var id) ? id : null;

    private static bool MarkSettled(BaseItem item, string value)
    {
        if (item.GetProviderId(MarkerKey) == value)
        {
            return false;
        }

        item.SetProviderId(MarkerKey, value);
        return true;
    }
}

/// <summary>Titres douteux gardés sur disque : la liste survit à un redémarrage du serveur.</summary>
internal sealed class IdentificationStore(string path, ILogger logger)
{
    private readonly Lock _lock = new();
    private Dictionary<Guid, DoubtfulTitle>? _entries;

    public IReadOnlyList<DoubtfulTitle> All()
    {
        lock (_lock)
        {
            return Entries().Values.ToList();
        }
    }

    public bool Contains(Guid id)
    {
        lock (_lock)
        {
            return Entries().ContainsKey(id);
        }
    }

    public DoubtfulTitle? Get(Guid id)
    {
        lock (_lock)
        {
            return Entries().GetValueOrDefault(id);
        }
    }

    public void Set(DoubtfulTitle entry)
    {
        lock (_lock)
        {
            Entries()[entry.ItemId] = entry;
            Save();
        }
    }

    public void Remove(Guid id)
    {
        lock (_lock)
        {
            if (Entries().Remove(id))
            {
                Save();
            }
        }
    }

    private void Save()
    {
        try
        {
            Directory.CreateDirectory(Path.GetDirectoryName(path)!);
            var temporary = path + ".tmp";
            File.WriteAllText(temporary, JsonSerializer.Serialize(_entries!.Values));
            File.Move(temporary, path, overwrite: true);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            logger.LogWarning("Prisme : liste des identifications douteuses non enregistrée ({Message})", e.Message);
        }
    }

    private Dictionary<Guid, DoubtfulTitle> Entries()
    {
        if (_entries is not null)
        {
            return _entries;
        }

        try
        {
            if (File.Exists(path))
            {
                _entries = JsonSerializer.Deserialize<List<DoubtfulTitle>>(File.ReadAllText(path))?.ToDictionary(e => e.ItemId);
            }
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or JsonException)
        {
            logger.LogWarning("Prisme : liste des identifications douteuses illisible ({Message})", e.Message);
        }

        return _entries ??= [];
    }
}
