using System.Globalization;
using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Sources;

/// <summary>Un épisode tel que TMDb le décrit.</summary>
public sealed record TmdbEpisode(int Season, int Number, string? Name, string? Overview, int? RuntimeMinutes, DateTime? AirDate);

/// <summary>Ce qu'une source sait d'un film ou d'une série. Tous les champs sont facultatifs.</summary>
public sealed class SourceData
{
    public string Source { get; init; } = string.Empty;

    public string? Title { get; set; }

    public string? Overview { get; set; }

    public string? Tagline { get; set; }

    public List<string> Genres { get; } = [];

    public List<string> Keywords { get; } = [];

    /// <summary>Classification du pays cible (ex. « 12 »), sans préfixe.</summary>
    public string? LocalRating { get; set; }

    public float? ImdbRating { get; set; }

    public int? RottenTomatoes { get; set; }

    public bool IsEmpty =>
        Title is null && Overview is null && Tagline is null && Genres.Count == 0 && Keywords.Count == 0 &&
        LocalRating is null && ImdbRating is null && RottenTomatoes is null;
}

internal static class Http
{
    public const string UserAgent = "PrismeMetadata/1.0 (plugin Jellyfin personnel)";

    public static async Task<JsonDocument?> GetJsonAsync(
        IHttpClientFactory factory, string url, ILogger logger, CancellationToken ct, IDictionary<string, string>? headers = null)
    {
        try
        {
            using var request = new HttpRequestMessage(HttpMethod.Get, url);
            request.Headers.UserAgent.ParseAdd(UserAgent);
            request.Headers.Accept.Add(new MediaTypeWithQualityHeaderValue("application/json"));
            if (headers is not null)
            {
                foreach (var (key, value) in headers)
                {
                    request.Headers.TryAddWithoutValidation(key, value);
                }
            }

            using var response = await factory.CreateClient().SendAsync(request, ct).ConfigureAwait(false);
            if (!response.IsSuccessStatusCode)
            {
                logger.LogDebug("Prisme : {Url} a répondu {Status}", Redact(url), (int)response.StatusCode);
                return null;
            }

            await using var stream = await response.Content.ReadAsStreamAsync(ct).ConfigureAwait(false);
            return await JsonDocument.ParseAsync(stream, cancellationToken: ct).ConfigureAwait(false);
        }
        catch (Exception e) when (e is HttpRequestException or JsonException or TaskCanceledException && !ct.IsCancellationRequested)
        {
            logger.LogWarning("Prisme : échec de {Url} ({Message})", Redact(url), e.Message);
            return null;
        }
    }

    /// <summary>Ne jamais écrire une clé API dans les journaux.</summary>
    public static string Redact(string url)
    {
        var index = url.IndexOf('?', StringComparison.Ordinal);
        return index < 0 ? url : url[..index];
    }

    public static string? Str(this JsonElement element, string name) =>
        element.ValueKind == JsonValueKind.Object && element.TryGetProperty(name, out var value) && value.ValueKind == JsonValueKind.String
            ? NullIfBlank(value.GetString())
            : null;

    public static string? NullIfBlank(string? value) => string.IsNullOrWhiteSpace(value) ? null : value.Trim();
}

/// <summary>TMDb : titre, résumé, slogan, genres, mots-clés et classification dans la langue cible.</summary>
public sealed class TmdbClient(IHttpClientFactory factory, ILogger<TmdbClient> logger)
{
    public async Task<SourceData?> GetAsync(bool isSeries, string? tmdbId, string? imdbId, string apiKey, string language, string country, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(apiKey))
        {
            return null;
        }

        tmdbId ??= imdbId is null ? null : await FindByImdbAsync(isSeries, imdbId, apiKey, ct).ConfigureAwait(false);
        if (tmdbId is null)
        {
            return null;
        }

        var kind = isSeries ? "tv" : "movie";
        var extra = isSeries ? "content_ratings,keywords" : "release_dates,keywords";
        var lang = $"{language}-{country}";
        var url = $"https://api.themoviedb.org/3/{kind}/{tmdbId}?language={lang}&append_to_response={extra}&api_key={Uri.EscapeDataString(apiKey)}";
        using var doc = await Http.GetJsonAsync(factory, url, logger, ct).ConfigureAwait(false);
        if (doc is null)
        {
            return null;
        }

        var root = doc.RootElement;
        var data = new SourceData
        {
            Source = "TMDb",
            Title = root.Str(isSeries ? "name" : "title"),
            Overview = root.Str("overview"),
            Tagline = root.Str("tagline"),
        };

        if (root.TryGetProperty("genres", out var genres) && genres.ValueKind == JsonValueKind.Array)
        {
            data.Genres.AddRange(genres.EnumerateArray().Select(g => g.Str("name")).OfType<string>());
        }

        if (root.TryGetProperty("keywords", out var keywords))
        {
            var list = keywords.TryGetProperty(isSeries ? "results" : "keywords", out var k) ? k : default;
            if (list.ValueKind == JsonValueKind.Array)
            {
                data.Keywords.AddRange(list.EnumerateArray().Select(x => x.Str("name")).OfType<string>().Take(25));
            }
        }

        data.LocalRating = isSeries ? SeriesRating(root, country) : MovieRating(root, country);
        return data;
    }

    /// <summary>Numéros des saisons d'une série TMDb (0 = épisodes spéciaux).</summary>
    public async Task<List<int>> GetSeasonNumbersAsync(string tvId, string apiKey, CancellationToken ct)
    {
        var url = $"https://api.themoviedb.org/3/tv/{tvId}?api_key={Uri.EscapeDataString(apiKey)}";
        using var doc = await Http.GetJsonAsync(factory, url, logger, ct).ConfigureAwait(false);
        if (doc is null || !doc.RootElement.TryGetProperty("seasons", out var seasons) || seasons.ValueKind != JsonValueKind.Array)
        {
            return [];
        }

        return seasons.EnumerateArray()
            .Where(x => x.TryGetProperty("season_number", out var n) && n.ValueKind == JsonValueKind.Number)
            .Select(x => x.GetProperty("season_number").GetInt32())
            .ToList();
    }

    /// <summary>Tous les épisodes d'une saison, dans une langue donnée (ex. « fr-FR »).</summary>
    public async Task<List<TmdbEpisode>> GetSeasonAsync(string tvId, int season, string apiKey, string language, CancellationToken ct)
    {
        var url = $"https://api.themoviedb.org/3/tv/{tvId}/season/{season}?language={language}&api_key={Uri.EscapeDataString(apiKey)}";
        using var doc = await Http.GetJsonAsync(factory, url, logger, ct).ConfigureAwait(false);
        if (doc is null || !doc.RootElement.TryGetProperty("episodes", out var episodes) || episodes.ValueKind != JsonValueKind.Array)
        {
            return [];
        }

        var list = new List<TmdbEpisode>();
        foreach (var e in episodes.EnumerateArray())
        {
            if (!e.TryGetProperty("episode_number", out var number) || number.ValueKind != JsonValueKind.Number)
            {
                continue;
            }

            int? runtime = e.TryGetProperty("runtime", out var r) && r.ValueKind == JsonValueKind.Number ? r.GetInt32() : null;
            DateTime? air = DateTime.TryParse(e.Str("air_date"), CultureInfo.InvariantCulture, DateTimeStyles.AssumeUniversal | DateTimeStyles.AdjustToUniversal, out var d)
                ? d
                : null;
            list.Add(new TmdbEpisode(season, number.GetInt32(), e.Str("name"), e.Str("overview"), runtime, air));
        }

        return list;
    }

    public async Task<string?> FindByImdbAsync(bool isSeries, string imdbId, string apiKey, CancellationToken ct)
    {
        var url = $"https://api.themoviedb.org/3/find/{Uri.EscapeDataString(imdbId)}?external_source=imdb_id&api_key={Uri.EscapeDataString(apiKey)}";
        using var doc = await Http.GetJsonAsync(factory, url, logger, ct).ConfigureAwait(false);
        if (doc is null || !doc.RootElement.TryGetProperty(isSeries ? "tv_results" : "movie_results", out var results) ||
            results.ValueKind != JsonValueKind.Array)
        {
            return null;
        }

        var first = results.EnumerateArray().FirstOrDefault();
        return first.ValueKind == JsonValueKind.Object && first.TryGetProperty("id", out var id)
            ? id.GetInt32().ToString(CultureInfo.InvariantCulture)
            : null;
    }

    private static string? MovieRating(JsonElement root, string country)
    {
        if (!root.TryGetProperty("release_dates", out var rd) || !rd.TryGetProperty("results", out var results))
        {
            return null;
        }

        foreach (var entry in results.EnumerateArray())
        {
            if (!string.Equals(entry.Str("iso_3166_1"), country, StringComparison.OrdinalIgnoreCase) ||
                !entry.TryGetProperty("release_dates", out var dates))
            {
                continue;
            }

            var cert = dates.EnumerateArray().Select(d => d.Str("certification")).FirstOrDefault(c => c is not null);
            if (cert is not null)
            {
                return cert;
            }
        }

        return null;
    }

    private static string? SeriesRating(JsonElement root, string country)
    {
        if (!root.TryGetProperty("content_ratings", out var cr) || !cr.TryGetProperty("results", out var results))
        {
            return null;
        }

        return results.EnumerateArray()
            .Where(e => string.Equals(e.Str("iso_3166_1"), country, StringComparison.OrdinalIgnoreCase))
            .Select(e => e.Str("rating"))
            .FirstOrDefault(r => r is not null);
    }
}

/// <summary>OMDb : notes IMDb et Rotten Tomatoes (nécessite l'identifiant IMDb).</summary>
public sealed class OmdbClient(IHttpClientFactory factory, ILogger<OmdbClient> logger)
{
    public async Task<SourceData?> GetAsync(string? imdbId, string apiKey, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(apiKey) || string.IsNullOrWhiteSpace(imdbId))
        {
            return null;
        }

        var url = $"https://www.omdbapi.com/?i={Uri.EscapeDataString(imdbId)}&plot=short&apikey={Uri.EscapeDataString(apiKey)}";
        using var doc = await Http.GetJsonAsync(factory, url, logger, ct).ConfigureAwait(false);
        if (doc is null || doc.RootElement.Str("Response") != "True")
        {
            return null;
        }

        var root = doc.RootElement;
        var data = new SourceData { Source = "OMDb" };
        if (float.TryParse(root.Str("imdbRating"), NumberStyles.Float, CultureInfo.InvariantCulture, out var imdb))
        {
            data.ImdbRating = imdb;
        }

        if (root.TryGetProperty("Ratings", out var ratings) && ratings.ValueKind == JsonValueKind.Array)
        {
            var rt = ratings.EnumerateArray().FirstOrDefault(r => r.Str("Source") == "Rotten Tomatoes").Str("Value");
            if (rt is not null && int.TryParse(rt.TrimEnd('%'), NumberStyles.Integer, CultureInfo.InvariantCulture, out var percent))
            {
                data.RottenTomatoes = percent;
            }
        }

        // Le résumé OMDb est en anglais : utile seulement comme matière pour Gemini.
        data.Overview = root.Str("Plot") is { } plot && plot != "N/A" ? plot : null;
        return data;
    }
}

/// <summary>Wikipédia dans la langue cible : résumé de l'article du film ou de la série.</summary>
public sealed class WikipediaClient(IHttpClientFactory factory, ILogger<WikipediaClient> logger)
{
    public async Task<SourceData?> GetAsync(string title, int? year, bool isSeries, string language, CancellationToken ct)
    {
        var hint = isSeries ? "série télévisée" : "film";
        var query = Uri.EscapeDataString($"{title} {year} {hint}".Trim());
        var host = $"https://{language}.wikipedia.org";
        var searchUrl = $"{host}/w/api.php?action=query&list=search&srsearch={query}&srlimit=1&format=json";
        using var search = await Http.GetJsonAsync(factory, searchUrl, logger, ct).ConfigureAwait(false);
        string? pageTitle = null;
        if (search is not null &&
            search.RootElement.TryGetProperty("query", out var q) &&
            q.TryGetProperty("search", out var hits) &&
            hits.ValueKind == JsonValueKind.Array)
        {
            pageTitle = hits.EnumerateArray().Select(h => h.Str("title")).FirstOrDefault();
        }

        if (pageTitle is null)
        {
            return null;
        }

        var summaryUrl = $"{host}/api/rest_v1/page/summary/{Uri.EscapeDataString(pageTitle.Replace(' ', '_'))}";
        using var summary = await Http.GetJsonAsync(factory, summaryUrl, logger, ct).ConfigureAwait(false);
        var extract = summary?.RootElement.Str("extract");
        return extract is null ? null : new SourceData { Source = $"Wikipédia ({pageTitle})", Overview = extract };
    }
}

/// <summary>Appel minimal à l'API Gemini avec réponse JSON.</summary>
public sealed class GeminiClient(IHttpClientFactory factory, ILogger<GeminiClient> logger)
{
    /// <summary>Adresse remplaçable pour les essais, sans clé ni appel réels.</summary>
    private static readonly string Host = Environment.GetEnvironmentVariable("PRISME_GEMINI_URL") ?? "https://generativelanguage.googleapis.com";

    public async Task<JsonDocument?> GenerateJsonAsync(string apiKey, string model, string prompt, CancellationToken ct, double temperature = 0.3)
    {
        if (string.IsNullOrWhiteSpace(apiKey))
        {
            return null;
        }

        var body = JsonSerializer.Serialize(new
        {
            contents = new[] { new { role = "user", parts = new[] { new { text = prompt } } } },
            generationConfig = new { responseMimeType = "application/json", temperature },
        });
        using var request = new HttpRequestMessage(
            HttpMethod.Post, $"{Host}/v1beta/models/{Uri.EscapeDataString(model)}:generateContent");
        request.Headers.TryAddWithoutValidation("x-goog-api-key", apiKey);
        request.Content = new StringContent(body, Encoding.UTF8, "application/json");

        try
        {
            using var response = await factory.CreateClient().SendAsync(request, ct).ConfigureAwait(false);
            if (!response.IsSuccessStatusCode)
            {
                logger.LogWarning("Prisme : Gemini a répondu {Status}", (int)response.StatusCode);
                return null;
            }

            using var doc = JsonDocument.Parse(await response.Content.ReadAsStringAsync(ct).ConfigureAwait(false));
            var text = new StringBuilder();
            if (doc.RootElement.TryGetProperty("candidates", out var candidates))
            {
                foreach (var part in candidates.EnumerateArray().FirstOrDefault().GetProperty("content").GetProperty("parts").EnumerateArray())
                {
                    text.Append(part.Str("text"));
                }
            }

            var raw = text.ToString();
            var start = raw.IndexOf('{', StringComparison.Ordinal);
            var end = raw.LastIndexOf('}');
            return start >= 0 && end > start ? JsonDocument.Parse(raw[start..(end + 1)]) : null;
        }
        catch (Exception e) when (e is HttpRequestException or JsonException or KeyNotFoundException or InvalidOperationException
                                   or TaskCanceledException && !ct.IsCancellationRequested)
        {
            logger.LogWarning("Prisme : réponse Gemini inutilisable ({Message})", e.Message);
            return null;
        }
    }
}
