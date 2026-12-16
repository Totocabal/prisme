using System.Collections.Concurrent;
using System.Globalization;
using System.Text;
using System.Text.RegularExpressions;
using Jellyfin.Plugin.PrismeMetadata.Sources;
using MediaBrowser.Controller.Entities;
using MediaBrowser.Controller.Entities.TV;
using MediaBrowser.Model.Entities;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata;

/// <summary>
/// Retrouve le bon épisode TMDb pour un fichier mal identifié, puis remet numéro, titre, résumé et date.
/// Ordre de reconnaissance : 1) titre présent dans le nom du fichier, 2) numéro déjà connu,
/// 3) durée, si une seule correspond dans la saison. N'agit que si le numéro ou le résumé manque
/// (ou si le titre du fichier désigne clairement un autre épisode).
/// </summary>
public sealed partial class EpisodeFixer(TmdbClient tmdb, GeminiClient gemini, ILogger<EpisodeFixer> logger)
{
    private const string MarkerValue = "e1";

    private static readonly TimeSpan CacheDuration = TimeSpan.FromHours(6);

    private readonly ConcurrentDictionary<string, (DateTime At, List<TmdbEpisode> Local, List<TmdbEpisode> English)> _seasons = new();

    private readonly ConcurrentDictionary<string, (DateTime At, List<int> Numbers)> _seasonLists = new();

    public static bool IsDone(BaseItem item) =>
        item.ProviderIds.TryGetValue(MetadataEnricher.MarkerKey, out var value) && value == MarkerValue;

    /// <summary>Corrige l'épisode en mémoire. Renvoie vrai s'il faut l'enregistrer.</summary>
    public async Task<bool> FixAsync(Episode episode, bool force, CancellationToken ct)
    {
        var config = Plugin.Instance?.Configuration;
        if (config is null || !config.FixEpisodes || episode.IsLocked || string.IsNullOrWhiteSpace(config.TmdbApiKey))
        {
            return false;
        }

        if (!force && IsDone(episode))
        {
            return false;
        }

        var series = episode.Series;
        if (series is null)
        {
            return false;
        }

        var fileTitle = config.MatchEpisodeByTitle ? ExtractTitle(episode, series.Name) : null;
        var missingNumber = episode.IndexNumber is null;
        var missingOverview = string.IsNullOrWhiteSpace(episode.Overview) && !Locked(episode, MetadataField.Overview);
        var rawName = LooksRaw(episode);
        var translate = config.TranslateExisting && !string.Equals(config.Language, "en", StringComparison.OrdinalIgnoreCase);
        var englishOverview = translate && !Locked(episode, MetadataField.Overview) && MetadataEnricher.LooksEnglish(episode.Overview);
        if (!missingNumber && !missingOverview && !rawName && !englishOverview && !translate && !force)
        {
            return false; // Rien à corriger : aucun appel réseau.
        }

        var tvId = await SeriesTmdbIdAsync(series, config.TmdbApiKey, ct).ConfigureAwait(false);
        if (tvId is null)
        {
            return false;
        }

        // Saison connue (dossier « Saison 2 »…) : on cherche dedans ; sinon dans toutes, spéciaux en dernier.
        List<int> seasonNumbers = episode.ParentIndexNumber is { } knownSeason
            ? [knownSeason]
            : (await SeasonNumbersAsync(tvId, config.TmdbApiKey, ct).ConfigureAwait(false))
                .OrderBy(n => n == 0 ? int.MaxValue : n).ToList();

        var language = $"{config.Language}-{config.Country}";
        var candidates = new List<(TmdbEpisode Local, TmdbEpisode? English)>();
        foreach (var season in seasonNumbers)
        {
            var (local, english) = await SeasonAsync(tvId, season, config.TmdbApiKey, language, ct).ConfigureAwait(false);
            candidates.AddRange(local.Select(l => (l, (TmdbEpisode?)english.FirstOrDefault(e => e.Number == l.Number))));
        }

        if (candidates.Count == 0)
        {
            return false;
        }

        // 1) Titre du fichier.
        (TmdbEpisode Local, TmdbEpisode? English)? match = null;
        var how = string.Empty;
        if (!string.IsNullOrWhiteSpace(fileTitle))
        {
            var best = candidates
                .Select(c => (c, Score: Math.Max(Similarity(fileTitle, c.Local.Name), Similarity(fileTitle, c.English?.Name))))
                .OrderByDescending(x => x.Score)
                .FirstOrDefault();
            if (best.Score >= 0.75)
            {
                match = best.c;
                how = "titre";
            }
        }

        // 2) Numéro déjà connu.
        if (match is null && episode.IndexNumber is { } number && episode.ParentIndexNumber is { } seasonNumber)
        {
            var byNumber = candidates.FirstOrDefault(c => c.Local.Season == seasonNumber && c.Local.Number == number);
            if (byNumber.Local is not null)
            {
                match = byNumber;
                how = "numéro";
            }
        }

        // 3) Durée : seulement si un seul épisode de la saison a cette durée (à une minute près).
        if (match is null && config.MatchEpisodeByRuntime && episode.RunTimeTicks is { } ticks && ticks > 0)
        {
            var minutes = TimeSpan.FromTicks(ticks).TotalMinutes;
            var sameLength = candidates.Where(c => c.Local.RuntimeMinutes is { } m && Math.Abs(m - minutes) <= 1.0).ToList();
            if (sameLength.Count == 1)
            {
                match = sameLength[0];
                how = "durée";
            }
        }

        if (match is not { } found)
        {
            logger.LogDebug("Prisme : aucun épisode TMDb reconnu pour {Path}", episode.Path);
            return false;
        }

        var target = found.Local;
        var changed = false;
        if (episode.IndexNumber != target.Number)
        {
            episode.IndexNumber = target.Number;
            episode.IndexNumberEnd = null;
            changed = true;
        }

        if (episode.ParentIndexNumber is null)
        {
            episode.ParentIndexNumber = target.Season;
            changed = true;
        }

        var title = target.Name ?? found.English?.Name;
        if (title is not null && !Locked(episode, MetadataField.Name) &&
            (rawName || string.IsNullOrWhiteSpace(episode.Name) || how == "titre" || missingNumber) &&
            !string.Equals(episode.Name, title, StringComparison.Ordinal))
        {
            episode.Name = title;
            changed = true;
        }

        // Titre resté en anglais alors qu'un titre traduit existe.
        if (translate && !Locked(episode, MetadataField.Name) && target.Name is { } localName && found.English?.Name is { } englishName &&
            !string.Equals(localName, englishName, StringComparison.OrdinalIgnoreCase) &&
            string.Equals(episode.Name, englishName, StringComparison.OrdinalIgnoreCase) && !GenericTitleRegex().IsMatch(localName))
        {
            episode.Name = localName;
            changed = true;
        }

        if ((string.IsNullOrWhiteSpace(episode.Overview) || englishOverview) && !Locked(episode, MetadataField.Overview))
        {
            var overview = target.Overview is { } localOverview && !MetadataEnricher.LooksEnglish(localOverview)
                ? localOverview
                : await TranslateAsync(englishOverview ? episode.Overview : target.Overview ?? found.English?.Overview, config, ct).ConfigureAwait(false);
            if (overview is not null)
            {
                episode.Overview = overview;
                changed = true;
            }
        }

        if (episode.PremiereDate is null && target.AirDate is { } aired)
        {
            episode.PremiereDate = aired;
            episode.ProductionYear = aired.Year;
            changed = true;
        }

        episode.SetProviderId(MetadataEnricher.MarkerKey, MarkerValue);
        logger.LogInformation(
            "Prisme : {Series} S{Season:00}E{Episode:00} « {Title} » reconnu par {How}",
            series.Name, target.Season, target.Number, title, how);
        return true;
    }

    private async Task<string?> TranslateAsync(string? english, Configuration.PluginConfiguration config, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(english))
        {
            return null;
        }

        if (string.Equals(config.Language, "en", StringComparison.OrdinalIgnoreCase) || string.IsNullOrWhiteSpace(config.GeminiApiKey))
        {
            return english; // Mieux qu'une fiche vide.
        }

        var prompt = $"Traduis ce résumé d'épisode en langue « {config.Language} », de façon naturelle, sans rien ajouter. " +
                     $"Réponds uniquement par un objet JSON {{\"resume\": \"...\"}}.\n\n{english}";
        using var answer = await gemini.GenerateJsonAsync(config.GeminiApiKey, config.GeminiModel, prompt, ct).ConfigureAwait(false);
        return answer?.RootElement.Str("resume") ?? english;
    }

    private async Task<string?> SeriesTmdbIdAsync(Series series, string apiKey, CancellationToken ct)
    {
        if (series.TryGetProviderId(MetadataProvider.Tmdb, out var id))
        {
            return id;
        }

        return series.TryGetProviderId(MetadataProvider.Imdb, out var imdb)
            ? await tmdb.FindByImdbAsync(true, imdb, apiKey, ct).ConfigureAwait(false)
            : null;
    }

    private async Task<List<int>> SeasonNumbersAsync(string tvId, string apiKey, CancellationToken ct)
    {
        if (_seasonLists.TryGetValue(tvId, out var cached) && DateTime.UtcNow - cached.At < CacheDuration)
        {
            return cached.Numbers;
        }

        var numbers = await tmdb.GetSeasonNumbersAsync(tvId, apiKey, ct).ConfigureAwait(false);
        _seasonLists[tvId] = (DateTime.UtcNow, numbers);
        return numbers;
    }

    private async Task<(List<TmdbEpisode> Local, List<TmdbEpisode> English)> SeasonAsync(
        string tvId, int season, string apiKey, string language, CancellationToken ct)
    {
        var key = $"{tvId}|{season}|{language}";
        if (_seasons.TryGetValue(key, out var cached) && DateTime.UtcNow - cached.At < CacheDuration)
        {
            return (cached.Local, cached.English);
        }

        var localTask = tmdb.GetSeasonAsync(tvId, season, apiKey, language, ct);
        var englishTask = tmdb.GetSeasonAsync(tvId, season, apiKey, "en-US", ct);
        await Task.WhenAll(localTask, englishTask).ConfigureAwait(false);
        _seasons[key] = (DateTime.UtcNow, localTask.Result, englishTask.Result);
        return (localTask.Result, englishTask.Result);
    }

    // ---------- Analyse du nom de fichier ----------

    [GeneratedRegex(@"\b(s\d{1,2}\s*e\d{1,3}(\s*-?\s*e\d{1,3})*|\d{1,2}x\d{1,3}|(19|20)\d{2}|\d{3,4}p|[xh]\.?26[45]|hevc|av1|web(-?dl|-?rip)?|bluray|brrip|bdrip|hdtv|dvdrip|aac|ac3|eac3|dts|ddp?5\.?1|multi|vff|vfq|vf2|vostfr|french|truefrench|subfrench|10bits?|hdr|remux|proper|repack)\b", RegexOptions.IgnoreCase)]
    private static partial Regex NoiseRegex();

    [GeneratedRegex(@"^(épisode|episode|ep\.?)\s*\d+$", RegexOptions.IgnoreCase)]
    private static partial Regex GenericTitleRegex();

    [GeneratedRegex(@"\[[^\]]*\]|\([^)]*\)|\{[^}]*\}")]
    private static partial Regex BracketsRegex();

    [GeneratedRegex(@"\bs\d{1,2}\s*e\d{1,3}\b|\b\d{1,2}x\d{1,3}\b|\b\d{3,4}p\b", RegexOptions.IgnoreCase)]
    private static partial Regex RawNameRegex();

    /// <summary>Titre probable de l'épisode d'après le nom du fichier (ex. « Show.S01E05.Le.Retour.1080p » → « Le Retour »).</summary>
    public static string? ExtractTitle(Episode episode, string? seriesName)
    {
        var file = System.IO.Path.GetFileNameWithoutExtension(episode.Path);
        if (string.IsNullOrWhiteSpace(file))
        {
            return null;
        }

        var text = BracketsRegex().Replace(file, " ");
        text = text.Replace('.', ' ').Replace('_', ' ');
        text = NoiseRegex().Replace(text, " ");
        if (!string.IsNullOrWhiteSpace(seriesName))
        {
            text = Regex.Replace(text, Regex.Escape(seriesName.Replace('.', ' ')), " ", RegexOptions.IgnoreCase);
        }

        text = Regex.Replace(text, @"^[\s\-–:#\d]+", string.Empty);       // numéro d'épisode en tête
        text = Regex.Replace(text, @"[\s\-–]+$", string.Empty);
        text = Regex.Replace(text, @"\s{2,}", " ").Trim(' ', '-', '–');
        return text.Length >= 3 ? text : null;
    }

    /// <summary>Le titre actuel est-il le nom du fichier brut (aucune métadonnée trouvée) ?</summary>
    private static bool LooksRaw(Episode episode)
    {
        if (string.IsNullOrWhiteSpace(episode.Name))
        {
            return true;
        }

        var file = System.IO.Path.GetFileNameWithoutExtension(episode.Path);
        return string.Equals(episode.Name, file, StringComparison.OrdinalIgnoreCase) || RawNameRegex().IsMatch(episode.Name);
    }

    /// <summary>Ressemblance de deux titres (0 à 1), insensible aux accents, à la casse et à la ponctuation.</summary>
    public static double Similarity(string? a, string? b)
    {
        var x = Normalize(a);
        var y = Normalize(b);
        if (x.Length == 0 || y.Length == 0)
        {
            return 0;
        }

        if (x == y)
        {
            return 1;
        }

        if (Math.Min(x.Length, y.Length) >= 6 && (x.Contains(y, StringComparison.Ordinal) || y.Contains(x, StringComparison.Ordinal)))
        {
            return 0.9;
        }

        var ta = x.Split(' ', StringSplitOptions.RemoveEmptyEntries).ToHashSet();
        var tb = y.Split(' ', StringSplitOptions.RemoveEmptyEntries).ToHashSet();
        var common = ta.Intersect(tb).Count();
        return 2.0 * common / (ta.Count + tb.Count);
    }

    private static string Normalize(string? value)
    {
        if (string.IsNullOrWhiteSpace(value))
        {
            return string.Empty;
        }

        var decomposed = value.Normalize(NormalizationForm.FormD);
        var sb = new StringBuilder(decomposed.Length);
        foreach (var ch in decomposed)
        {
            if (CharUnicodeInfo.GetUnicodeCategory(ch) == UnicodeCategory.NonSpacingMark)
            {
                continue;
            }

            sb.Append(char.IsLetterOrDigit(ch) ? char.ToLowerInvariant(ch) : ' ');
        }

        return Regex.Replace(sb.ToString(), @"\s+", " ").Trim();
    }

    private static bool Locked(BaseItem item, MetadataField field) => item.LockedFields?.Contains(field) == true;
}
