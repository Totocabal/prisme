using System.Globalization;
using System.Text.Json;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Sources;

/// <summary>Une série TMDb, réduite à ce qu'une fiche de film peut reprendre.</summary>
public sealed record TmdbShow(
    int Id, string Name, string? OriginalName, string? Overview, DateTime? FirstAired, float? Rating,
    IReadOnlyList<string> Genres, string? PosterPath);

/// <summary>
/// Séries TMDb pour les fichiers rangés comme films : compilations de courts métrages, épisodes spéciaux…
/// TMDb les classe parmi les séries, que l'identification d'un film ne consulte pas.
/// </summary>
public sealed class TmdbTvClient(IHttpClientFactory factory, ILogger<TmdbTvClient> logger)
{
    /// <summary>Adresses remplaçables pour les essais, sans clé ni appel réels (mêmes variables que la recherche d'images).</summary>
    private static readonly string Api = Environment.GetEnvironmentVariable("PRISME_TMDB_URL") ?? "https://api.themoviedb.org";

    public static readonly string ImageBase = Environment.GetEnvironmentVariable("PRISME_TMDB_IMAGES_URL") ?? "https://image.tmdb.org";

    public async Task<IReadOnlyList<TmdbShow>> SearchAsync(string query, string apiKey, string language, string country, CancellationToken ct)
    {
        var found = await SearchOnceAsync(query, apiKey, language, country, ct).ConfigureAwait(false);
        var simpler = TmdbImageClient.Simplify(query);
        if (found.Count == 0 && simpler.Length > 0 && simpler != query)
        {
            found = await SearchOnceAsync(simpler, apiKey, language, country, ct).ConfigureAwait(false);
        }

        // TMDb ne trouve rien dès qu'un mot manque à son titre (« farm », « le mouton ») : on retire les derniers mots.
        foreach (var shorter in ShorterQueries(simpler.Length > 0 ? simpler : query))
        {
            if (found.Count > 0)
            {
                break;
            }

            found = await SearchOnceAsync(shorter, apiKey, language, country, ct).ConfigureAwait(false);
        }

        return found;
    }

    public async Task<TmdbShow?> GetAsync(int id, string apiKey, string language, string country, CancellationToken ct)
    {
        var show = await GetOnceAsync(id, $"{language}-{country}", apiKey, ct).ConfigureAwait(false);
        // Beaucoup de courts métrages n'ont pas de résumé traduit : l'anglais vaut mieux qu'une fiche vide.
        if (show is not null && string.IsNullOrWhiteSpace(show.Overview))
        {
            var english = await GetOnceAsync(id, "en-US", apiKey, ct).ConfigureAwait(false);
            show = show with { Overview = english?.Overview };
        }

        return show;
    }

    /// <summary>Le texte privé de ses derniers mots, au plus quatre fois et jamais sous deux mots.</summary>
    internal static IEnumerable<string> ShorterQueries(string query)
    {
        var words = query.Split(' ', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
        for (var count = words.Length - 1; count >= Math.Max(2, words.Length - 4); count--)
        {
            yield return string.Join(' ', words.Take(count));
        }
    }

    private async Task<TmdbShow?> GetOnceAsync(int id, string language, string apiKey, CancellationToken ct)
    {
        var url = $"{Api}/3/tv/{id.ToString(CultureInfo.InvariantCulture)}?language={Uri.EscapeDataString(language)}&api_key={Uri.EscapeDataString(apiKey)}";
        using var doc = await Http.GetJsonAsync(factory, url, logger, ct).ConfigureAwait(false);
        return doc is null ? null : Parse(doc.RootElement);
    }

    private async Task<List<TmdbShow>> SearchOnceAsync(string query, string apiKey, string language, string country, CancellationToken ct)
    {
        var url = $"{Api}/3/search/tv?query={Uri.EscapeDataString(query)}&language={Uri.EscapeDataString($"{language}-{country}")}&api_key={Uri.EscapeDataString(apiKey)}";
        using var doc = await Http.GetJsonAsync(factory, url, logger, ct).ConfigureAwait(false);
        if (doc is null || !doc.RootElement.TryGetProperty("results", out var results) || results.ValueKind != JsonValueKind.Array)
        {
            return [];
        }

        return results.EnumerateArray().Select(Parse).OfType<TmdbShow>().ToList();
    }

    internal static TmdbShow? Parse(JsonElement show)
    {
        if (!show.TryGetProperty("id", out var idValue) || !idValue.TryGetInt32(out var id) || show.Str("name") is not { } name)
        {
            return null;
        }

        var date = show.Str("first_air_date");
        DateTime? aired = DateTime.TryParseExact(date, "yyyy-MM-dd", CultureInfo.InvariantCulture, DateTimeStyles.AssumeUniversal | DateTimeStyles.AdjustToUniversal, out var d)
            ? d
            : null;
        float? rating = show.TryGetProperty("vote_average", out var vote) && vote.ValueKind == JsonValueKind.Number && vote.GetSingle() > 0
            ? vote.GetSingle()
            : null;
        var genres = show.TryGetProperty("genres", out var list) && list.ValueKind == JsonValueKind.Array
            ? list.EnumerateArray().Select(g => g.Str("name")).OfType<string>().ToList()
            : [];
        return new TmdbShow(id, name, show.Str("original_name"), show.Str("overview"), aired, rating, genres, show.Str("poster_path"));
    }
}
