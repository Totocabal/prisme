using Jellyfin.Plugin.PrismeMetadata.Identification;
using MediaBrowser.Controller.Entities.Movies;
using MediaBrowser.Controller.Entities.TV;
using MediaBrowser.Controller.Library;
using MediaBrowser.Controller.Providers;

namespace Jellyfin.Plugin.PrismeMetadata.Providers;

/// <summary>
/// S'exécute à la fin de chaque actualisation de métadonnées, après TMDb : complète ce qui manque.
/// « Remplacer toutes les métadonnées » relance aussi le traitement Prisme.
/// </summary>
public class PrismeMovieProvider(MetadataEnricher enricher, TmdbSeriesFiller series, TitleIdentifier identifier) : ICustomMetadataProvider<Movie>, IHasOrder
{
    public string Name => "Prisme Métadonnées";

    /// <summary>Après la lecture du fichier par Jellyfin (ordre 100) : la durée est alors connue.</summary>
    public int Order => 200;

    public async Task<ItemUpdateType> FetchAsync(Movie item, MetadataRefreshOptions options, CancellationToken cancellationToken)
    {
        // Film rattaché à une série TMDb : rempli à chaque fois, même si le traitement Prisme est désactivé.
        var update = await series.FillAsync(item, options, cancellationToken).ConfigureAwait(false);
        // Nom du fichier et durée : identifie un film inconnu ou repère un homonyme choisi par erreur.
        if (await identifier.CheckAsync(item, options, cancellationToken).ConfigureAwait(false))
        {
            update |= ItemUpdateType.MetadataEdit;
        }

        if (!RefreshRules.ShouldRun(options, out var force))
        {
            return update;
        }

        return await enricher.EnrichAsync(item, force, cancellationToken).ConfigureAwait(false)
            ? update | ItemUpdateType.MetadataEdit
            : update;
    }
}

/// <summary>Même traitement pour les séries.</summary>
public class PrismeSeriesProvider(MetadataEnricher enricher, TitleIdentifier identifier) : ICustomMetadataProvider<Series>, IHasOrder
{
    public string Name => "Prisme Métadonnées";

    public int Order => 200;

    public async Task<ItemUpdateType> FetchAsync(Series item, MetadataRefreshOptions options, CancellationToken cancellationToken)
    {
        var update = await identifier.CheckAsync(item, options, cancellationToken).ConfigureAwait(false)
            ? ItemUpdateType.MetadataEdit
            : ItemUpdateType.None;
        if (!RefreshRules.ShouldRun(options, out var force))
        {
            return update;
        }

        return await enricher.EnrichAsync(item, force, cancellationToken).ConfigureAwait(false)
            ? update | ItemUpdateType.MetadataEdit
            : update;
    }
}

/// <summary>Épisodes : retrouve numéro, titre, résumé et date quand le fichier a été mal reconnu.</summary>
public class PrismeEpisodeProvider(EpisodeFixer fixer) : ICustomMetadataProvider<Episode>
{
    public string Name => "Prisme Métadonnées";

    public async Task<ItemUpdateType> FetchAsync(Episode item, MetadataRefreshOptions options, CancellationToken cancellationToken)
    {
        if (!RefreshRules.ShouldRun(options, out _))
        {
            return ItemUpdateType.None;
        }

        // Épisodes : on ne force que sur « Remplacer toutes les métadonnées », pour ne pas rappeler TMDb
        // pour chaque épisode quand on actualise une série entière.
        return await fixer.FixAsync(item, options.ReplaceAllMetadata, cancellationToken).ConfigureAwait(false)
            ? ItemUpdateType.MetadataEdit
            : ItemUpdateType.None;
    }
}

/// <summary>Quand le plugin intervient pendant une actualisation.</summary>
internal static class RefreshRules
{
    /// <summary>
    /// Actualisation manuelle (menu « Actualiser les métadonnées » d'un élément) : le plugin retraite l'élément,
    /// même déjà complété, si l'option est active. Actualisation automatique : seulement si « à chaque actualisation » est coché.
    /// </summary>
    public static bool ShouldRun(MetadataRefreshOptions options, out bool force)
    {
        var config = Plugin.Instance?.Configuration;
        var manual = !options.IsAutomated && config?.RefreshOnManualUpdate == true;
        force = options.ReplaceAllMetadata || manual;
        return config is not null && (manual || config.RunDuringRefresh);
    }
}
