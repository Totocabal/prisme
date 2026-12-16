using System.Globalization;
using System.Text.Json;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Sources;

/// <summary>Un film (kind « movie ») ou une série (« tv ») trouvé par la recherche TMDb.</summary>
public sealed record TmdbCandidate(
    string Kind, int Id, string Title, string? OriginalTitle, int? Year, string? Overview, string? PosterPath, double Popularity);

/// <summary>Ce qui départage des candidats : durée (d'un film ou d'un épisode type) et nombre d'épisodes.</summary>
public sealed record TmdbMatchDetails(int? RuntimeMinutes, int? EpisodeCount, string? ImdbId);

/// <summary>Recherche et détails TMDb pour l'identification par nom de fichier et durée.</summary>
public sealed class TmdbMatchClient(IHttpClientFactory factory, ILogger<TmdbMatchClient> logger)
{
    /// <summary>Adresses remplaçables pour les essais, sans clé ni appel réels (mêmes variables que la recherche d'images).</summary>
    private static readonly string Api = Environment.GetEnvironmentVariable("PRISME_TMDB_URL") ?? "https://api.themoviedb.org";

    public static readonly string ImageBase = Environment.GetEnvironmentVariable("PRISME_TMDB_IMAGES_URL") ?? "https://image.tmdb.org";

    public async Task<IReadOnlyList<TmdbCandidate>> SearchAsync(
        string kind, string query, int? year, string apiKey, string language, string country, CancellationToken ct)
    {
        var yearParameter = year is null
            ? string.Empty
            : (kind == "tv" ? "&first_air_date_year=" : "&year=") + year.Value.ToString(CultureInfo.InvariantCulture);
        var url = $"{Api}/3/search/{kind}?query={Uri.EscapeDataString(query)}&include_adult=false{yearParameter}"
            + $"&language={Uri.EscapeDataString($"{language}-{country}")}&api_key={Uri.EscapeDataString(apiKey)}";
        using var doc = await Http.GetJsonAsync(factory, url, logger, ct).ConfigureAwait(false);
        if (doc is null || !doc.RootElement.TryGetProperty("results", out var results) || results.ValueKind != JsonValueKind.Array)
        {
            return [];
        }

        return results.EnumerateArray().Select(r => Parse(kind, r)).OfType<TmdbCandidate>().ToList();
    }

    public async Task<TmdbMatchDetails?> GetDetailsAsync(string kind, int id, string apiKey, CancellationToken ct)
    {
        var extra = kind == "tv" ? "&append_to_response=external_ids" : string.Empty;
        var url = $"{Api}/3/{kind}/{id.ToString(CultureInfo.InvariantCulture)}?api_key={Uri.EscapeDataString(apiKey)}{extra}";
        using var doc = await Http.GetJsonAsync(factory, url, logger, ct).ConfigureAwait(false);
        if (doc is null)
        {
            return null;
        }

        var root = doc.RootElement;
        if (kind != "tv")
        {
            return new TmdbMatchDetails(PositiveInt(root, "runtime"), null, root.Str("imdb_id"));
        }

        // Durée d'un épisode : la liste officielle est souvent vide, le dernier épisode diffusé la donne alors.
        int? runtime = null;
        if (root.TryGetProperty("episode_run_time", out var runtimes) && runtimes.ValueKind == JsonValueKind.Array)
        {
            var values = runtimes.EnumerateArray().Where(v => v.ValueKind == JsonValueKind.Number).Select(v => v.GetInt32()).Where(v => v > 0).Order().ToList();
            runtime = values.Count > 0 ? values[values.Count / 2] : null;
        }

        if (runtime is null && root.TryGetProperty("last_episode_to_air", out var last) && last.ValueKind == JsonValueKind.Object)
        {
            runtime = PositiveInt(last, "runtime");
        }

        var imdb = root.TryGetProperty("external_ids", out var ids) ? ids.Str("imdb_id") : null;
        return new TmdbMatchDetails(runtime, PositiveInt(root, "number_of_episodes"), imdb);
    }

    /// <summary>Un candidat précis, pour vérifier l'identification déjà posée par Jellyfin.</summary>
    public async Task<TmdbCandidate?> GetCandidateAsync(string kind, int id, string apiKey, string language, string country, CancellationToken ct)
    {
        var url = $"{Api}/3/{kind}/{id.ToString(CultureInfo.InvariantCulture)}?language={Uri.EscapeDataString($"{language}-{country}")}"
            + $"&api_key={Uri.EscapeDataString(apiKey)}";
        using var doc = await Http.GetJsonAsync(factory, url, logger, ct).ConfigureAwait(false);
        return doc is null ? null : Parse(kind, doc.RootElement);
    }

    public static string? PosterUrl(string? path, int width = 342) =>
        path is null ? null : $"{ImageBase}/t/p/w{width.ToString(CultureInfo.InvariantCulture)}{path}";

    private static TmdbCandidate? Parse(string kind, JsonElement element)
    {
        if (!element.TryGetProperty("id", out var idValue) || !idValue.TryGetInt32(out var id))
        {
            return null;
        }

        var tv = kind == "tv";
        if (element.Str(tv ? "name" : "title") is not { } title)
        {
            return null;
        }

        var date = element.Str(tv ? "first_air_date" : "release_date");
        int? year = date is { Length: >= 4 } && int.TryParse(date[..4], NumberStyles.None, CultureInfo.InvariantCulture, out var y) ? y : null;
        var popularity = element.TryGetProperty("popularity", out var p) && p.ValueKind == JsonValueKind.Number ? p.GetDouble() : 0;
        return new TmdbCandidate(kind, id, title, element.Str(tv ? "original_name" : "original_title"), year,
            element.Str("overview"), element.Str("poster_path"), popularity);
    }

    private static int? PositiveInt(JsonElement element, string name) =>
        element.TryGetProperty(name, out var value) && value.ValueKind == JsonValueKind.Number && value.TryGetInt32(out var n) && n > 0 ? n : null;
}
