using System.Globalization;
using Jellyfin.Plugin.PrismeMetadata.Identification;
using MediaBrowser.Controller.Entities;
using MediaBrowser.Controller.Entities.Movies;
using MediaBrowser.Controller.Entities.TV;
using MediaBrowser.Controller.Library;
using MediaBrowser.Controller.Providers;
using MediaBrowser.Model.Entities;
using MediaBrowser.Model.Providers;

namespace Jellyfin.Plugin.PrismeMetadata.Providers;

/// <summary>
/// Propositions de « Identifier » classées par Prisme : nom du fichier, année et durée, note affichée dans le résumé.
/// Choisir une proposition pose l'identifiant TMDb ; la source TMDb de Jellyfin remplit alors fiche et images.
/// </summary>
internal static class IdentifyResults
{
    /// <summary>Nom de la source TMDb de Jellyfin : le choix est traité comme un résultat TMDb ordinaire.</summary>
    public const string TmdbProviderName = "TheMovieDb";

    public static async Task<IEnumerable<RemoteSearchResult>> SearchAsync(
        TitleIdentifier identifier, ILibraryManager library, ItemLookupInfo info, string kind, bool isFolder, CancellationToken ct)
    {
        if (!identifier.Available)
        {
            return [];
        }

        // Un numéro TMDb saisi : la source TMDb de Jellyfin s'en occupe déjà.
        if (info.GetProviderId(MetadataProvider.Tmdb) is not null || info.GetProviderId(MetadataProvider.Imdb) is not null)
        {
            return [];
        }

        var item = string.IsNullOrEmpty(info.Path) ? null : library.FindByPath(info.Path, isFolder);
        var proposals = await identifier.ProposeAsync(item, kind, info.Path, info.Name, info.Year, ct).ConfigureAwait(false);
        return proposals.Take(6).Select(p => new RemoteSearchResult
        {
            Name = p.Name,
            ProductionYear = p.Year,
            Overview = $"Prisme : correspondance {p.Score.ToString(CultureInfo.InvariantCulture)} % ({p.Reason}). {p.Overview}".Trim(),
            ImageUrl = p.PosterUrl,
            SearchProviderName = TmdbProviderName,
            ProviderIds = p.ImdbId is null
                ? new Dictionary<string, string> { [nameof(MetadataProvider.Tmdb)] = p.TmdbId.ToString(CultureInfo.InvariantCulture) }
                : new Dictionary<string, string>
                {
                    [nameof(MetadataProvider.Tmdb)] = p.TmdbId.ToString(CultureInfo.InvariantCulture),
                    [nameof(MetadataProvider.Imdb)] = p.ImdbId,
                },
        }).ToList();
    }
}

public sealed class PrismeMovieIdentifyProvider(TitleIdentifier identifier, ILibraryManager library, IHttpClientFactory factory)
    : IRemoteMetadataProvider<Movie, MovieInfo>
{
    public string Name => "Prisme (nom du fichier et durée)";

    public Task<IEnumerable<RemoteSearchResult>> GetSearchResults(MovieInfo searchInfo, CancellationToken cancellationToken) =>
        IdentifyResults.SearchAsync(identifier, library, searchInfo, "movie", false, cancellationToken);

    /// <summary>Les données viennent de la source TMDb de Jellyfin une fois l'identifiant posé.</summary>
    public Task<MetadataResult<Movie>> GetMetadata(MovieInfo info, CancellationToken cancellationToken) =>
        Task.FromResult(new MetadataResult<Movie>());

    public Task<HttpResponseMessage> GetImageResponse(string url, CancellationToken cancellationToken) =>
        factory.CreateClient().GetAsync(new Uri(url), cancellationToken);
}

public sealed class PrismeSeriesIdentifyProvider(TitleIdentifier identifier, ILibraryManager library, IHttpClientFactory factory)
    : IRemoteMetadataProvider<Series, SeriesInfo>
{
    public string Name => "Prisme (nom du dossier et durée)";

    public Task<IEnumerable<RemoteSearchResult>> GetSearchResults(SeriesInfo searchInfo, CancellationToken cancellationToken) =>
        IdentifyResults.SearchAsync(identifier, library, searchInfo, "tv", true, cancellationToken);

    public Task<MetadataResult<Series>> GetMetadata(SeriesInfo info, CancellationToken cancellationToken) =>
        Task.FromResult(new MetadataResult<Series>());

    public Task<HttpResponseMessage> GetImageResponse(string url, CancellationToken cancellationToken) =>
        factory.CreateClient().GetAsync(new Uri(url), cancellationToken);
}
