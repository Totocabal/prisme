using Jellyfin.Data.Enums;
using MediaBrowser.Controller.Entities;
using MediaBrowser.Controller.Entities.TV;
using MediaBrowser.Controller.Library;
using MediaBrowser.Model.Tasks;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Tasks;

/// <summary>Parcourt toute la bibliothèque (films et séries) et complète les éléments pas encore traités.</summary>
public class EnrichLibraryTask(ILibraryManager libraryManager, MetadataEnricher enricher, EpisodeFixer fixer, ILogger<EnrichLibraryTask> logger)
    : IScheduledTask
{
    public string Name => "Compléter les métadonnées";

    public string Key => "PrismeMetadataEnrich";

    public string Description => "Complète résumés, tags, classification, titre, slogan et notes des films et séries, et corrige les épisodes mal identifiés.";

    public string Category => "Prisme";

    public Task ExecuteAsync(IProgress<double> progress, CancellationToken cancellationToken) =>
        EnrichAll(libraryManager, enricher, fixer, logger, force: false, progress, cancellationToken);

    public IEnumerable<TaskTriggerInfo> GetDefaultTriggers() =>
    [
        new TaskTriggerInfo { Type = TaskTriggerInfoType.DailyTrigger, TimeOfDayTicks = TimeSpan.FromHours(3).Ticks },
    ];

    internal static async Task EnrichAll(
        ILibraryManager libraryManager, MetadataEnricher enricher, EpisodeFixer fixer, ILogger logger, bool force,
        IProgress<double> progress, CancellationToken cancellationToken)
    {
        var config = Plugin.Instance?.Configuration;
        var items = libraryManager.GetItemList(new InternalItemsQuery
        {
            IncludeItemTypes = [BaseItemKind.Movie, BaseItemKind.Series],
            IsVirtualItem = false,
            Recursive = true,
        });

        var todo = force ? items : items.Where(i => !MetadataEnricher.IsDone(i)).ToList();

        // Épisodes : seuls ceux à qui il manque le numéro, le résumé ou un vrai titre déclenchent des appels.
        var episodes = config?.FixEpisodes == true
            ? libraryManager.GetItemList(new InternalItemsQuery
            {
                IncludeItemTypes = [BaseItemKind.Episode],
                IsVirtualItem = false,
                Recursive = true,
            }).OfType<Episode>().Where(e => force || !EpisodeFixer.IsDone(e)).ToList()
            : [];
        var total = todo.Count + episodes.Count;
        logger.LogInformation("Prisme : {Count} élément(s) à traiter", todo.Count);
        for (var index = 0; index < todo.Count; index++)
        {
            cancellationToken.ThrowIfCancellationRequested();
            var item = todo[index];
            try
            {
                if (await enricher.EnrichAsync(item, force, cancellationToken).ConfigureAwait(false))
                {
                    await item.UpdateToRepositoryAsync(ItemUpdateType.MetadataEdit, cancellationToken).ConfigureAwait(false);
                }
            }
            catch (Exception e) when (e is not OperationCanceledException)
            {
                logger.LogWarning(e, "Prisme : échec pour « {Name} »", item.Name);
            }

            progress.Report(100.0 * (index + 1) / Math.Max(1, total));
            await Task.Delay(Math.Max(0, config?.DelayBetweenItemsMs ?? 1500), cancellationToken).ConfigureAwait(false);
        }

        logger.LogInformation("Prisme : {Count} épisode(s) à vérifier", episodes.Count);
        for (var index = 0; index < episodes.Count; index++)
        {
            cancellationToken.ThrowIfCancellationRequested();
            var episode = episodes[index];
            try
            {
                if (await fixer.FixAsync(episode, force, cancellationToken).ConfigureAwait(false))
                {
                    await episode.UpdateToRepositoryAsync(ItemUpdateType.MetadataEdit, cancellationToken).ConfigureAwait(false);
                }
            }
            catch (Exception e) when (e is not OperationCanceledException)
            {
                logger.LogWarning(e, "Prisme : échec pour l'épisode {Path}", episode.Path);
            }

            progress.Report(100.0 * (todo.Count + index + 1) / Math.Max(1, total));
        }
    }
}

/// <summary>À lancer à la main après un changement de réglages : retraite tout, y compris les éléments déjà complétés.</summary>
public class ReprocessLibraryTask(ILibraryManager libraryManager, MetadataEnricher enricher, EpisodeFixer fixer, ILogger<ReprocessLibraryTask> logger)
    : IScheduledTask
{
    public string Name => "Recompléter toutes les métadonnées";

    public string Key => "PrismeMetadataReprocess";

    public string Description => "Retraite tous les films et séries, même déjà complétés. Les champs verrouillés restent intacts.";

    public string Category => "Prisme";

    public Task ExecuteAsync(IProgress<double> progress, CancellationToken cancellationToken) =>
        EnrichLibraryTask.EnrichAll(libraryManager, enricher, fixer, logger, force: true, progress, cancellationToken);

    public IEnumerable<TaskTriggerInfo> GetDefaultTriggers() => [];
}
