using System.Globalization;
using System.Text;
using System.Text.Json;
using Jellyfin.Plugin.PrismeMetadata.Configuration;
using Jellyfin.Plugin.PrismeMetadata.Sources;
using MediaBrowser.Controller.Entities;
using MediaBrowser.Controller.Entities.Movies;
using MediaBrowser.Controller.Entities.TV;
using MediaBrowser.Model.Entities;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata;

/// <summary>
/// Cœur du plugin : rassemble TMDb, OMDb et Wikipédia, applique directement les faits (titre,
/// classification, notes, genres) et confie à Gemini ce qui demande de la rédaction (résumé, tags, slogan).
/// Règles : on ne remplit que les champs vides ou restés en anglais, et jamais un champ verrouillé.
/// </summary>
public sealed class MetadataEnricher(
    TmdbClient tmdb,
    OmdbClient omdb,
    WikipediaClient wikipedia,
    GeminiClient gemini,
    ILogger<MetadataEnricher> logger)
{
    /// <summary>Repère enregistré sur l'élément une fois traité, pour ne pas rappeler les API à chaque scan.</summary>
    public const string MarkerKey = "PrismeMeta";

    private const string MarkerVersion = "1";

    private static readonly HashSet<string> EnglishWords = new(StringComparer.OrdinalIgnoreCase)
    {
        "the", "and", "of", "to", "in", "is", "his", "her", "their", "with", "when", "for", "who", "from", "after", "an", "must",
    };

    private static readonly HashSet<string> FrenchWords = new(StringComparer.OrdinalIgnoreCase)
    {
        "le", "la", "les", "de", "des", "et", "un", "une", "du", "dans", "est", "son", "sa", "ses", "qui", "pour", "avec", "au", "aux",
    };

    /// <summary>Genres anglais (TMDb, IMDb) et leur équivalent français utilisé par TMDb.</summary>
    private static readonly Dictionary<string, string> FrenchGenres = new(StringComparer.OrdinalIgnoreCase)
    {
        ["Action"] = "Action", ["Adventure"] = "Aventure", ["Animation"] = "Animation", ["Comedy"] = "Comédie",
        ["Crime"] = "Crime", ["Documentary"] = "Documentaire", ["Drama"] = "Drame", ["Family"] = "Familial",
        ["Fantasy"] = "Fantastique", ["History"] = "Histoire", ["Horror"] = "Horreur", ["Music"] = "Musique",
        ["Mystery"] = "Mystère", ["Romance"] = "Romance", ["Science Fiction"] = "Science-Fiction", ["Sci-Fi"] = "Science-Fiction",
        ["TV Movie"] = "Téléfilm", ["Thriller"] = "Thriller", ["War"] = "Guerre", ["Western"] = "Western",
        ["Action & Adventure"] = "Action & Aventure", ["Kids"] = "Enfants", ["News"] = "Actualités", ["Reality"] = "Réalité",
        ["Sci-Fi & Fantasy"] = "Science-Fiction & Fantastique", ["Soap"] = "Feuilleton", ["Talk"] = "Talk-show",
        ["War & Politics"] = "Guerre & Politique", ["Biography"] = "Biographie", ["Musical"] = "Comédie musicale",
        ["Sport"] = "Sport", ["Film-Noir"] = "Film noir", ["Suspense"] = "Suspense", ["Children"] = "Enfants",
    };

    public static bool IsDone(BaseItem item) =>
        item.ProviderIds.TryGetValue(MarkerKey, out var value) && value == MarkerVersion;

    /// <summary>Complète l'élément en mémoire. Renvoie vrai s'il faut l'enregistrer.</summary>
    public async Task<bool> EnrichAsync(BaseItem item, bool force, CancellationToken ct)
    {
        var config = Plugin.Instance?.Configuration;
        if (config is null || item is not (Movie or Series) || item.IsLocked)
        {
            return false;
        }

        if (!force && IsDone(item))
        {
            return false;
        }

        var isSeries = item is Series;
        var targetIsEnglish = string.Equals(config.Language, "en", StringComparison.OrdinalIgnoreCase);
        item.TryGetProviderId(MetadataProvider.Tmdb, out var tmdbId);
        item.TryGetProviderId(MetadataProvider.Imdb, out var imdbId);

        var wantsRatings = config.UseImdbRating || config.UseRottenTomatoes;
        var overviewMissing = config.FillOverview && !Locked(item, MetadataField.Overview) &&
                              (string.IsNullOrWhiteSpace(item.Overview) || (!targetIsEnglish && LooksEnglish(item.Overview)));

        var tmdbTask = tmdb.GetAsync(isSeries, tmdbId, imdbId, config.TmdbApiKey, config.Language, config.Country, ct);
        var omdbTask = wantsRatings || overviewMissing
            ? omdb.GetAsync(imdbId, config.OmdbApiKey, ct)
            : Task.FromResult<SourceData?>(null);
        var wikiTask = overviewMissing && config.UseWikipedia
            ? wikipedia.GetAsync(item.OriginalTitle ?? item.Name, item.ProductionYear, isSeries, config.Language, ct)
            : Task.FromResult<SourceData?>(null);
        await Task.WhenAll(tmdbTask, omdbTask, wikiTask).ConfigureAwait(false);
        var fromTmdb = tmdbTask.Result;
        var fromOmdb = omdbTask.Result;
        var fromWiki = wikiTask.Result;

        var changed = false;

        // ---- Faits repris directement des sources ----

        if (config.FillLocalizedTitle && !Locked(item, MetadataField.Name) && fromTmdb?.Title is { } localTitle &&
            !string.Equals(localTitle, item.Name, StringComparison.OrdinalIgnoreCase) &&
            (string.IsNullOrWhiteSpace(item.OriginalTitle) || string.Equals(item.Name, item.OriginalTitle, StringComparison.OrdinalIgnoreCase)))
        {
            if (string.IsNullOrWhiteSpace(item.OriginalTitle))
            {
                item.OriginalTitle = item.Name;
            }

            item.Name = localTitle;
            changed = true;
        }

        if (config.FillOfficialRating && !Locked(item, MetadataField.OfficialRating) &&
            string.IsNullOrWhiteSpace(item.OfficialRating) && fromTmdb?.LocalRating is { } rating)
        {
            // Même format que le fournisseur TMDb de Jellyfin : « FR-12 ».
            item.OfficialRating = string.Equals(config.Country, "US", StringComparison.OrdinalIgnoreCase)
                ? rating
                : $"{config.Country.ToUpperInvariant()}-{rating}";
            changed = true;
        }

        if (config.FillGenres && !Locked(item, MetadataField.Genres) && item.Genres.Length == 0 && fromTmdb?.Genres.Count > 0)
        {
            item.Genres = fromTmdb.Genres.Distinct(StringComparer.OrdinalIgnoreCase).ToArray();
            changed = true;
        }

        // Genres restés en anglais : traduits avec la correspondance utilisée par TMDb en français.
        if (config.TranslateExisting && !targetIsEnglish && string.Equals(config.Language, "fr", StringComparison.OrdinalIgnoreCase) &&
            !Locked(item, MetadataField.Genres) && item.Genres.Any(g => FrenchGenres.TryGetValue(g, out var fr) && fr != g))
        {
            item.Genres = item.Genres.Select(g => FrenchGenres.TryGetValue(g, out var fr) ? fr : g)
                .Distinct(StringComparer.OrdinalIgnoreCase).ToArray();
            changed = true;
        }

        if (config.UseImdbRating && fromOmdb?.ImdbRating is { } imdb && item.CommunityRating != imdb)
        {
            item.CommunityRating = imdb;
            changed = true;
        }

        if (config.UseRottenTomatoes && fromOmdb?.RottenTomatoes is { } rt && item.CriticRating != rt)
        {
            item.CriticRating = rt;
            changed = true;
        }

        if (config.FillTagline && string.IsNullOrWhiteSpace(item.Tagline) && fromTmdb?.Tagline is { } tagline &&
            (targetIsEnglish || !LooksEnglish(tagline)))
        {
            item.Tagline = tagline;
            changed = true;
        }

        if (overviewMissing && fromTmdb?.Overview is { } tmdbOverview && (targetIsEnglish || !LooksEnglish(tmdbOverview)))
        {
            item.Overview = tmdbOverview;
            overviewMissing = false;
            changed = true;
        }

        // ---- Rédaction confiée à Gemini ----

        var wantsTags = config.FillTags && config.MaxNewTags > 0 && !Locked(item, MetadataField.Tags);
        var translateTags = config.TranslateExisting && !targetIsEnglish && item.Tags.Length > 0 && !Locked(item, MetadataField.Tags);
        var translateTagline = config.FillTagline && !targetIsEnglish &&
                               !string.IsNullOrWhiteSpace(item.Tagline) && LooksEnglish(item.Tagline);
        if ((overviewMissing || wantsTags || translateTagline || translateTags) && !string.IsNullOrWhiteSpace(config.GeminiApiKey))
        {
            var prompt = BuildPrompt(item, isSeries, config, overviewMissing, wantsTags, translateTagline, translateTags, fromTmdb, fromOmdb, fromWiki);
            using var answer = await gemini.GenerateJsonAsync(config.GeminiApiKey, config.GeminiModel, prompt, ct).ConfigureAwait(false);
            if (answer is not null)
            {
                changed |= ApplyGemini(item, answer.RootElement, config, overviewMissing, wantsTags, translateTagline, translateTags);
            }
            else
            {
                // Pas de repère : l'élément sera retenté au prochain passage.
                return changed;
            }
        }

        item.SetProviderId(MarkerKey, MarkerVersion);
        logger.LogInformation("Prisme : « {Name} » complété", item.Name);
        return true;
    }

    private static bool ApplyGemini(
        BaseItem item, JsonElement root, PluginConfiguration config, bool overview, bool tags, bool tagline, bool translateTags)
    {
        var changed = false;

        // Tags existants traduits (même nombre, même ordre) : on remplace avant d'ajouter les nouveaux.
        if (translateTags && root.TryGetProperty("tags_traduits", out var translated) && translated.ValueKind == JsonValueKind.Array)
        {
            var list = translated.EnumerateArray().Where(t => t.ValueKind == JsonValueKind.String)
                .Select(t => Capitalize(t.GetString()!.Trim())).Where(t => t.Length is > 1 and <= 40).ToList();
            if (list.Count == item.Tags.Length && !list.SequenceEqual(item.Tags, StringComparer.Ordinal))
            {
                item.Tags = list.Distinct(StringComparer.OrdinalIgnoreCase).ToArray();
                changed = true;
            }
        }

        if (overview && root.Str("resume") is { } resume && resume.Length > 40)
        {
            item.Overview = resume;
            changed = true;
        }

        if (tags && root.TryGetProperty("tags", out var tagArray) && tagArray.ValueKind == JsonValueKind.Array)
        {
            var existing = new HashSet<string>(item.Tags, StringComparer.OrdinalIgnoreCase);
            var added = tagArray.EnumerateArray()
                .Where(t => t.ValueKind == JsonValueKind.String)
                .Select(t => Capitalize(t.GetString()!.Trim()))
                .Where(t => t.Length is > 1 and <= 30 && existing.Add(t))
                .Take(config.MaxNewTags)
                .ToList();
            if (added.Count > 0)
            {
                item.Tags = [.. item.Tags, .. added];
                changed = true;
            }
        }

        if (tagline && root.Str("slogan") is { } slogan && slogan.Length <= 160)
        {
            item.Tagline = slogan;
            changed = true;
        }

        return changed;
    }

    private static string BuildPrompt(
        BaseItem item, bool isSeries, PluginConfiguration config, bool overview, bool tags, bool tagline, bool translateTags,
        SourceData? fromTmdb, SourceData? fromOmdb, SourceData? fromWiki)
    {
        string language;
        try
        {
            language = CultureInfo.GetCultureInfo(config.Language).DisplayName;
        }
        catch (CultureNotFoundException)
        {
            language = config.Language;
        }

        var sb = new StringBuilder();
        sb.AppendLine(CultureInfo.InvariantCulture, $"Tu complètes la fiche d'une médiathèque personnelle. Langue cible : {language} ({config.Language}).");
        sb.AppendLine("Appuie-toi d'abord sur les SOURCES ci-dessous. N'invente aucun fait (acteur, date, lieu, fin de l'histoire).");
        sb.AppendLine();
        var year = item.ProductionYear is { } y ? $" ({y})" : string.Empty;
        sb.AppendLine(CultureInfo.InvariantCulture, $"{(isSeries ? "SÉRIE" : "FILM")} : {item.Name}{year}");
        if (!string.IsNullOrWhiteSpace(item.OriginalTitle) && item.OriginalTitle != item.Name)
        {
            sb.AppendLine(CultureInfo.InvariantCulture, $"Titre original : {item.OriginalTitle}");
        }

        if (item.Genres.Length > 0)
        {
            sb.AppendLine(CultureInfo.InvariantCulture, $"Genres : {string.Join(", ", item.Genres)}");
        }

        if (item.Tags.Length > 0)
        {
            sb.AppendLine(CultureInfo.InvariantCulture, $"Tags existants : {string.Join(", ", item.Tags)}");
        }

        if (!string.IsNullOrWhiteSpace(item.Overview))
        {
            sb.AppendLine(CultureInfo.InvariantCulture, $"Résumé actuel : {item.Overview}");
        }

        sb.AppendLine();
        sb.AppendLine("SOURCES :");
        foreach (var source in new[] { fromTmdb, fromWiki, fromOmdb }.OfType<SourceData>())
        {
            if (source.Overview is { } text)
            {
                sb.AppendLine(CultureInfo.InvariantCulture, $"- {source.Source}, résumé : {Truncate(text, 1500)}");
            }

            if (source.Keywords.Count > 0)
            {
                sb.AppendLine(CultureInfo.InvariantCulture, $"- {source.Source}, mots-clés : {string.Join(", ", source.Keywords)}");
            }
        }

        sb.AppendLine();
        sb.AppendLine("Réponds uniquement par un objet JSON avec ces clés :");
        sb.AppendLine(overview
            ? "- \"resume\" : résumé de 2 à 4 phrases dans la langue cible, sans révéler la fin. Reprends un résumé des sources s'il existe dans cette langue ; sinon traduis et condense. Si les sources ne suffisent pas, chaîne vide."
            : "- \"resume\" : chaîne vide.");
        sb.AppendLine(tags
            ? $"- \"tags\" : jusqu'à {config.MaxNewTags} tags d'ambiance ou de thème dans la langue cible (1 à 3 mots, ex. « Huis clos », « Feel good », « Voyage dans le temps »), différents des tags existants et des genres."
            : "- \"tags\" : tableau vide.");
        sb.AppendLine(tagline
            ? $"- \"slogan\" : traduction naturelle de ce slogan dans la langue cible : « {item.Tagline} »."
            : "- \"slogan\" : chaîne vide.");
        sb.AppendLine(translateTags
            ? $"- \"tags_traduits\" : les {item.Tags.Length} tags existants, dans le même ordre, traduits dans la langue cible (laisse tels quels ceux qui y sont déjà ou qui sont des noms propres)."
            : "- \"tags_traduits\" : tableau vide.");
        return sb.ToString();
    }

    private static bool Locked(BaseItem item, MetadataField field) => item.LockedFields?.Contains(field) == true;

    /// <summary>Repère simple : plus de mots anglais courants que de mots français courants.</summary>
    public static bool LooksEnglish(string? text)
    {
        if (string.IsNullOrWhiteSpace(text))
        {
            return false;
        }

        var words = text.Split(new[] { ' ', ',', '.', ';', ':', '!', '?', '\'', '’', '"', '(', ')', '\n' }, StringSplitOptions.RemoveEmptyEntries);
        var english = words.Count(EnglishWords.Contains);
        var french = words.Count(FrenchWords.Contains);
        return english >= 2 && english > french;
    }

    private static string Capitalize(string value) =>
        value.Length == 0 ? value : char.ToUpper(value[0], CultureInfo.CurrentCulture) + value[1..];

    private static string Truncate(string value, int max) => value.Length <= max ? value : value[..max] + "…";
}
