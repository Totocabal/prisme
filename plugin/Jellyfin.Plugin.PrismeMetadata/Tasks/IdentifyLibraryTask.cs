using Jellyfin.Data.Enums;
using Jellyfin.Plugin.PrismeMetadata.Identification;
using MediaBrowser.Controller.Entities;
using MediaBrowser.Controller.Library;
using MediaBrowser.Model.Tasks;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Tasks;

/// <summary>
/// Vérifie l'identification des films et séries déjà présents : nom du fichier et durée contre la fiche TMDb.
/// Les titres sûrs sont corrigés seulement s'ils n'avaient aucune fiche ; les autres doutes attendent l'administrateur.
/// </summary>
public class IdentifyLibraryTask(ILibraryManager libraryManager, TitleIdentifier identifier, ILogger<IdentifyLibraryTask> logger)
    : IScheduledTask
{
    public string Name => "Vérifier l'identification des films et séries";

    public string Key => "PrismeIdentify";

    public string Description =>
        "Compare le nom des fichiers et leur durée aux fiches TMDb. Identifie les titres inconnus et liste les doutes dans Administration > Prisme > Identification.";

    public string Category => "Prisme";

    public async Task ExecuteAsync(IProgress<double> progress, CancellationToken cancellationToken)
    {
        if (!identifier.Available)
        {
            logger.LogInformation("Prisme : identification impossible sans clé TMDb");
            return;
        }

        var todo = libraryManager.GetItemList(new InternalItemsQuery
        {
            IncludeItemTypes = [BaseItemKind.Movie, BaseItemKind.Series],
            IsVirtualItem = false,
            Recursive = true,
        }).Where(i => !TitleIdentifier.IsSettled(i)).ToList();
        logger.LogInformation("Prisme : {Count} titre(s) à vérifier", todo.Count);

        var delay = Math.Max(0, Plugin.Instance?.Configuration.DelayBetweenItemsMs ?? 1500);
        for (var index = 0; index < todo.Count; index++)
        {
            cancellationToken.ThrowIfCancellationRequested();
            var item = todo[index];
            try
            {
                if (await identifier.CheckAsync(item, null, cancellationToken).ConfigureAwait(false))
                {
                    await item.UpdateToRepositoryAsync(ItemUpdateType.MetadataEdit, cancellationToken).ConfigureAwait(false);
                }
            }
            catch (Exception e) when (e is not OperationCanceledException)
            {
                logger.LogWarning(e, "Prisme : identification impossible pour « {Name} »", item.Name);
            }

            progress.Report(100.0 * (index + 1) / todo.Count);
            await Task.Delay(delay, cancellationToken).ConfigureAwait(false);
        }
    }

    /// <summary>Chaque nuit : rattrape les séries dont les épisodes n'avaient pas encore de durée lors de l'ajout.</summary>
    public IEnumerable<TaskTriggerInfo> GetDefaultTriggers() =>
    [
        new TaskTriggerInfo { Type = TaskTriggerInfoType.DailyTrigger, TimeOfDayTicks = TimeSpan.FromHours(4).Ticks },
    ];
}
