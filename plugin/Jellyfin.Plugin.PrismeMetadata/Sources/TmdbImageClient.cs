using System.Globalization;
using System.Text.Json;
using System.Text.RegularExpressions;
using MediaBrowser.Model.Entities;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Sources;

/// <summary>Un titre TMDb dont on peut reprendre les images. Kind : movie, tv ou collection.</summary>
public sealed record ImageTitle(string Kind, int Id, string Name, int? Year);

/// <summary>Une image proposée, avec une version légère pour l'aperçu.</summary>
public sealed record FoundImage(
    string ProviderName, string Url, string ThumbnailUrl, int? Width, int? Height, string? Language, double? CommunityRating, int? VoteCount, ImageType Type);

/// <summary>Recherche d'images par titre, pour les fiches sans identifiant TMDb ou avec des visuels qui ne conviennent pas.</summary>
public sealed partial class TmdbImageClient(IHttpClientFactory factory, ILogger<TmdbImageClient> logger)
{
    /// <summary>Adresses remplaçables pour les essais, sans clé ni appel réels.</summary>
    private static readonly string Api = Environment.GetEnvironmentVariable("PRISME_TMDB_URL") ?? "https://api.themoviedb.org";
    private static readonly string Images = Environment.GetEnvironmentVariable("PRISME_TMDB_IMAGES_URL") ?? "https://image.tmdb.org";

    public static readonly string[] Kinds = ["movie", "tv", "collection"];

    /// <summary>Films, séries et sagas correspondant au texte ; le genre de la fiche modifiée passe en premier.</summary>
    public async Task<IReadOnlyList<ImageTitle>> SearchAsync(string query, string? preferredKind, string apiKey, string language, CancellationToken ct)
    {
        var found = await SearchOnceAsync(query, apiKey, language, ct).ConfigureAwait(false);
        var simpler = Simplify(query);
        if (found.Count == 0 && simpler.Length > 0 && simpler != query)
        {
            found = await SearchOnceAsync(simpler, apiKey, language, ct).ConfigureAwait(false);
        }

        return found.OrderBy(t => t.Kind == preferredKind ? 0 : 1).Take(30).ToList();
    }

    /// <summary>« Saga Alien » ou « Alien (1979) » ne donnent rien sur TMDb : ne garder que le titre.</summary>
    internal static string Simplify(string query) => Spaces().Replace(Noise().Replace(query, " "), " ").Trim(' ', '-', ':');

    public async Task<IReadOnlyList<FoundImage>> GetImagesAsync(
        string kind, int id, ImageType type, bool allLanguages, string apiKey, string language, CancellationToken ct)
    {
        var group = type switch
        {
            ImageType.Primary => "posters",
            ImageType.Backdrop or ImageType.Thumb or ImageType.Art => "backdrops",
            ImageType.Logo => "logos",
            _ => null,
        };
        if (group is null)
        {
            return [];
        }

        var filter = allLanguages ? string.Empty : $"&include_image_language={Uri.EscapeDataString(language)},en,null";
        using var doc = await Http.GetJsonAsync(
            factory, $"{Api}/3/{kind}/{id}/images?api_key={Uri.EscapeDataString(apiKey)}{filter}", logger, ct).ConfigureAwait(false);
        if (doc is null || !doc.RootElement.TryGetProperty(group, out var list) || list.ValueKind != JsonValueKind.Array)
        {
            return [];
        }

        // Une affiche ou une vignette se lit dans la langue du foyer ; un fond d'écran est plus beau sans texte.
        string?[] order = type == ImageType.Backdrop ? [null, language, "en"] : [language, "en", null];
        return list.EnumerateArray()
            .Where(i => i.Str("file_path") is not null)
            .Select(i => ToImage(i, type))
            .OrderBy(i => Array.IndexOf(order, i.Language) is >= 0 and var rank ? rank : order.Length)
            .ToList();
    }

    private static FoundImage ToImage(JsonElement image, ImageType type)
    {
        // TMDb fournit chaque logo vectoriel aussi en PNG, seul format que le serveur sait enregistrer.
        var path = SvgExtension().Replace(image.Str("file_path")!, ".png");
        var size = type == ImageType.Primary ? "w342" : "w500";
        return new FoundImage(
            "TMDb", $"{Images}/t/p/original{path}", $"{Images}/t/p/{size}{path}", Number(image, "width"), Number(image, "height"),
            image.Str("iso_639_1"),
            image.TryGetProperty("vote_average", out var vote) && vote.ValueKind == JsonValueKind.Number ? vote.GetDouble() : null,
            Number(image, "vote_count"), type);
    }

    private async Task<List<ImageTitle>> SearchOnceAsync(string query, string apiKey, string language, CancellationToken ct)
    {
        var parameters = $"query={Uri.EscapeDataString(query)}&language={Uri.EscapeDataString(language)}&api_key={Uri.EscapeDataString(apiKey)}";
        var titles = Http.GetJsonAsync(factory, $"{Api}/3/search/multi?{parameters}", logger, ct);
        var sagas = Http.GetJsonAsync(factory, $"{Api}/3/search/collection?{parameters}", logger, ct);
        using var titlesDoc = await titles.ConfigureAwait(false);
        using var sagasDoc = await sagas.ConfigureAwait(false);
        return Titles(titlesDoc, null).Concat(Titles(sagasDoc, "collection")).DistinctBy(t => (t.Kind, t.Id)).ToList();
    }

    private static IEnumerable<ImageTitle> Titles(JsonDocument? doc, string? fixedKind)
    {
        if (doc is null || !doc.RootElement.TryGetProperty("results", out var results) || results.ValueKind != JsonValueKind.Array)
        {
            yield break;
        }

        foreach (var entry in results.EnumerateArray())
        {
            // La recherche générale renvoie aussi des personnes : sans intérêt ici.
            var kind = fixedKind ?? entry.Str("media_type");
            if (kind is null || !Kinds.Contains(kind) || Number(entry, "id") is not { } id || (entry.Str("title") ?? entry.Str("name")) is not { } name)
            {
                continue;
            }

            var date = entry.Str("release_date") ?? entry.Str("first_air_date");
            int? year = date?.Length >= 4 && int.TryParse(date[..4], NumberStyles.None, CultureInfo.InvariantCulture, out var y) ? y : null;
            yield return new ImageTitle(kind, id, name, year);
        }
    }

    private static int? Number(JsonElement element, string name) =>
        element.TryGetProperty(name, out var value) && value.ValueKind == JsonValueKind.Number && value.TryGetInt32(out var number) ? number : null;

    [GeneratedRegex(@"\b(la\s+)?(saga|collection|trilogie|intégrale)\b|\(\d{4}\)", RegexOptions.IgnoreCase)]
    private static partial Regex Noise();

    [GeneratedRegex(@"\s+")]
    private static partial Regex Spaces();

    [GeneratedRegex(@"\.svg$", RegexOptions.IgnoreCase)]
    private static partial Regex SvgExtension();
}
