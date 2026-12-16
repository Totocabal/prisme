using System.Collections.Concurrent;
using System.Globalization;
using Jellyfin.Plugin.PrismeMetadata.Sources;
using MediaBrowser.Controller.Entities;
using MediaBrowser.Controller.Entities.Movies;
using MediaBrowser.Controller.Library;
using MediaBrowser.Controller.Providers;
using MediaBrowser.Model.Entities;
using MediaBrowser.Model.Providers;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Providers;

/// <summary>
/// Un film rattaché à une série TMDb (compilation de courts métrages, épisode spécial). L'identifiant vit à part :
/// celui des films TMDb désignerait une autre œuvre portant le même numéro.
/// </summary>
public static class TmdbSeriesForMovies
{
    public const string ProviderKey = "PrismeTmdbTv";

    public static int? IdOf(IHasProviderIds item) =>
        item.GetProviderId(ProviderKey) is { } raw && int.TryParse(raw, NumberStyles.None, CultureInfo.InvariantCulture, out var id) ? id : null;

    internal static Configuration.PluginConfiguration? Config =>
        Plugin.Instance?.Configuration is { TmdbApiKey: { Length: > 0 } } config ? config : null;
}

/// <summary>Champ « TMDb (série) » de l'identification et de l'éditeur : on peut y taper le numéro de la série.</summary>
public sealed class TmdbSeriesExternalId : IExternalId
{
    // Jellyfin ajoute le type au libellé : « ID TheMovieDb Séries », à côté de « ID TheMovieDb Film ».
    public string ProviderName => "TheMovieDb";

    public string Key => TmdbSeriesForMovies.ProviderKey;

    public ExternalIdMediaType? Type => ExternalIdMediaType.Series;

    public bool Supports(IHasProviderIds item) => item is Movie;
}

/// <summary>Lien vers la série sur TMDb, sur la fiche du film.</summary>
public sealed class TmdbSeriesExternalUrl : IExternalUrlProvider
{
    public string Name => "TMDb (série)";

    public IEnumerable<string> GetExternalUrls(BaseItem item)
    {
        if (item is Movie && TmdbSeriesForMovies.IdOf(item) is { } id)
        {
            yield return $"https://www.themoviedb.org/tv/{id.ToString(CultureInfo.InvariantCulture)}";
        }
    }
}

/// <summary>
/// Propose les séries TMDb dans « Identifier » d'un film. L'interface demande aussi les sources désactivées,
/// donc les résultats apparaissent même si la médiathèque n'a pas coché cette source.
/// </summary>
public sealed class TmdbSeriesMovieProvider(TmdbTvClient client, IHttpClientFactory factory) : IRemoteMetadataProvider<Movie, MovieInfo>
{
    public string Name => "TMDb (séries) · Prisme";

    public async Task<IEnumerable<RemoteSearchResult>> GetSearchResults(MovieInfo searchInfo, CancellationToken cancellationToken)
    {
        if (TmdbSeriesForMovies.Config is not { } config)
        {
            return [];
        }

        IReadOnlyList<TmdbShow> shows;
        if (TmdbSeriesForMovies.IdOf(searchInfo) is { } id)
        {
            var show = await client.GetAsync(id, config.TmdbApiKey, config.Language, config.Country, cancellationToken).ConfigureAwait(false);
            shows = show is null ? [] : [show];
        }
        else if (!string.IsNullOrWhiteSpace(searchInfo.Name))
        {
            shows = await client.SearchAsync(searchInfo.Name.Trim(), config.TmdbApiKey, config.Language, config.Country, cancellationToken).ConfigureAwait(false);
        }
        else
        {
            return [];
        }

        return shows.Take(10).Select(show => new RemoteSearchResult
        {
            Name = show.Name,
            ProductionYear = show.FirstAired?.Year,
            PremiereDate = show.FirstAired,
            Overview = show.Overview,
            ImageUrl = show.PosterPath is null ? null : $"{TmdbTvClient.ImageBase}/t/p/w342{show.PosterPath}",
            SearchProviderName = Name,
            ProviderIds = new Dictionary<string, string>
            {
                [TmdbSeriesForMovies.ProviderKey] = show.Id.ToString(CultureInfo.InvariantCulture),
            },
        }).ToList();
    }

    /// <summary>Utilisé seulement si la médiathèque a coché la source ; sinon <see cref="TmdbSeriesFiller"/> s'en charge.</summary>
    public async Task<MetadataResult<Movie>> GetMetadata(MovieInfo info, CancellationToken cancellationToken)
    {
        var result = new MetadataResult<Movie>();
        if (TmdbSeriesForMovies.Config is not { } config || TmdbSeriesForMovies.IdOf(info) is not { } id)
        {
            return result;
        }

        var show = await client.GetAsync(id, config.TmdbApiKey, config.Language, config.Country, cancellationToken).ConfigureAwait(false);
        if (show is null)
        {
            return result;
        }

        var movie = new Movie();
        movie.SetProviderId(TmdbSeriesForMovies.ProviderKey, id.ToString(CultureInfo.InvariantCulture));
        TmdbSeriesFiller.Apply(movie, show, replace: true);
        result.Item = movie;
        result.HasMetadata = true;
        return result;
    }

    public Task<HttpResponseMessage> GetImageResponse(string url, CancellationToken cancellationToken) =>
        factory.CreateClient().GetAsync(new Uri(url), cancellationToken);
}

/// <summary>
/// Remplit un film rattaché à une série TMDb à la fin de chaque actualisation, quelles que soient les sources cochées
/// dans la médiathèque : titre, résumé, date, genres, note et images de la série.
/// </summary>
public sealed class TmdbSeriesFiller(TmdbTvClient client, TmdbImageClient images, IProviderManager providers, ILogger<TmdbSeriesFiller> logger)
{
    private static readonly ImageType[] ImageTypes = [ImageType.Primary, ImageType.Backdrop, ImageType.Logo];

    /// <summary>Films dont les images de la série attendent la fin de l'actualisation (voir <see cref="AfterRefreshAsync"/>).</summary>
    private readonly ConcurrentDictionary<Guid, (int Id, DateTime At)> pendingImages = new();

    public async Task<ItemUpdateType> FillAsync(Movie item, MetadataRefreshOptions options, CancellationToken ct)
    {
        if (TmdbSeriesForMovies.IdOf(item) is not { } id || TmdbSeriesForMovies.Config is not { } config)
        {
            return ItemUpdateType.None;
        }

        var update = ItemUpdateType.None;
        // Pendant l'identification, TMDb cherche aussi un film du même nom et peut en ajouter les identifiants :
        // ils désigneraient une autre œuvre et ramèneraient ses données à la prochaine actualisation.
        foreach (var key in new[] { nameof(MetadataProvider.Tmdb), nameof(MetadataProvider.Imdb), nameof(MetadataProvider.TmdbCollection) })
        {
            if (item.ProviderIds.Remove(key))
            {
                update |= ItemUpdateType.MetadataEdit;
            }
        }

        var replace = options.ReplaceAllMetadata;
        var missingImages = ImageTypes.Any(type => !item.HasImage(type, 0));
        if (!replace && !options.ReplaceAllImages && !string.IsNullOrWhiteSpace(item.Overview) && !missingImages)
        {
            return update;
        }

        var show = await client.GetAsync(id, config.TmdbApiKey, config.Language, config.Country, ct).ConfigureAwait(false);
        if (show is null)
        {
            return update;
        }

        if (replace || string.IsNullOrWhiteSpace(item.Overview))
        {
            Apply(item, show, replace);
            update |= ItemUpdateType.MetadataEdit;
        }

        if (options.ImageRefreshMode == MetadataRefreshMode.FullRefresh && ImageTypes.Any(options.IsReplacingImage))
        {
            // Les sources d'images de la médiathèque (capture d'une image de la vidéo…) passent après nous et
            // remplaceraient l'affiche de la série : on l'enregistre une fois l'actualisation terminée.
            pendingImages[item.Id] = (id, DateTime.UtcNow);
        }
        else if (await SaveImagesAsync(item, id, config, replace, ct).ConfigureAwait(false))
        {
            update |= ItemUpdateType.ImageUpdate;
        }

        return update;
    }

    /// <summary>Appelé quand Jellyfin a enregistré un élément : pose les images de la série mises en attente.</summary>
    public async Task AfterRefreshAsync(BaseItem item, CancellationToken ct)
    {
        if (item is not Movie movie || !pendingImages.TryRemove(item.Id, out var pending))
        {
            return;
        }

        // Une attente trop ancienne ou un film rattaché entre-temps à une autre série ne vaut plus rien.
        if (DateTime.UtcNow - pending.At > TimeSpan.FromMinutes(10) || TmdbSeriesForMovies.IdOf(movie) != pending.Id
            || TmdbSeriesForMovies.Config is not { } config)
        {
            return;
        }

        if (await SaveImagesAsync(movie, pending.Id, config, replace: true, ct).ConfigureAwait(false))
        {
            await movie.UpdateToRepositoryAsync(ItemUpdateType.ImageUpdate, ct).ConfigureAwait(false);
            logger.LogInformation("Prisme : images de la série TMDb {Id} posées sur « {Name} »", pending.Id, movie.Name);
        }
    }

    /// <summary>Reprend la série dans la fiche ; un champ verrouillé dans l'éditeur n'est jamais écrasé.</summary>
    internal static void Apply(Movie item, TmdbShow show, bool replace)
    {
        // Seuls certains champs se verrouillent dans Jellyfin (titre, résumé, genres…) ; les autres suivent « replace ».
        bool Writable(MetadataField? field, bool empty) => (replace || empty) && (field is null || !item.LockedFields.Contains(field.Value));

        if (Writable(MetadataField.Name, string.IsNullOrWhiteSpace(item.Name)))
        {
            item.Name = show.Name;
        }

        if (Writable(null, string.IsNullOrWhiteSpace(item.OriginalTitle)) && show.OriginalName is not null)
        {
            item.OriginalTitle = show.OriginalName;
        }

        if (Writable(MetadataField.Overview, string.IsNullOrWhiteSpace(item.Overview)) && show.Overview is not null)
        {
            item.Overview = show.Overview;
        }

        if (Writable(null, item.ProductionYear is null) && show.FirstAired is { } aired)
        {
            item.PremiereDate = aired;
            item.ProductionYear = aired.Year;
        }

        if (Writable(null, item.CommunityRating is null) && show.Rating is { } rating)
        {
            item.CommunityRating = rating;
        }

        if (Writable(MetadataField.Genres, item.Genres.Length == 0) && show.Genres.Count > 0)
        {
            item.Genres = [.. show.Genres];
        }
    }

    private async Task<bool> SaveImagesAsync(Movie item, int id, Configuration.PluginConfiguration config, bool replace, CancellationToken ct)
    {
        var saved = false;
        foreach (var type in ImageTypes)
        {
            if (!replace && item.HasImage(type, 0))
            {
                continue;
            }

            var found = await images.GetImagesAsync("tv", id, type, false, config.TmdbApiKey, config.Language, ct).ConfigureAwait(false);
            if (found.Count == 0)
            {
                continue;
            }

            try
            {
                if (type == ImageType.Backdrop && replace)
                {
                    // Les fonds d'un film trouvé par erreur resteraient sinon derrière celui de la série.
                    for (var index = item.GetImages(ImageType.Backdrop).Count() - 1; index > 0; index--)
                    {
                        await item.DeleteImageAsync(ImageType.Backdrop, index).ConfigureAwait(false);
                    }
                }

                // Index 0 : remplace le premier fond au lieu d'en ajouter un.
                await providers.SaveImage(item, found[0].Url, type, type == ImageType.Backdrop ? 0 : null, ct).ConfigureAwait(false);
                saved = true;
            }
            catch (Exception e) when (e is HttpRequestException or IOException)
            {
                logger.LogWarning(e, "Prisme : image {Type} de la série TMDb {Id} non enregistrée", type, id);
            }
        }

        return saved;
    }
}

/// <summary>Prévient <see cref="TmdbSeriesFiller"/> à la fin de chaque actualisation, après les sources d'images.</summary>
public sealed class TmdbSeriesImageWatcher(ILibraryManager library, TmdbSeriesFiller filler, ILogger<TmdbSeriesImageWatcher> logger)
    : Microsoft.Extensions.Hosting.IHostedService
{
    public Task StartAsync(CancellationToken cancellationToken)
    {
        library.ItemUpdated += OnItemUpdated;
        return Task.CompletedTask;
    }

    public Task StopAsync(CancellationToken cancellationToken)
    {
        library.ItemUpdated -= OnItemUpdated;
        return Task.CompletedTask;
    }

    private void OnItemUpdated(object? sender, ItemChangeEventArgs e) => _ = RunAsync(e.Item);

    private async Task RunAsync(BaseItem item)
    {
        try
        {
            await filler.AfterRefreshAsync(item, CancellationToken.None).ConfigureAwait(false);
        }
        catch (Exception e) when (e is HttpRequestException or IOException or InvalidOperationException)
        {
            logger.LogWarning(e, "Prisme : images de la série non posées sur « {Name} »", item.Name);
        }
    }
}
