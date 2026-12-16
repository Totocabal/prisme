using System.Collections.Concurrent;
using MediaBrowser.Controller.Entities.TV;
using MediaBrowser.Controller.Library;
using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Identification;

/// <summary>
/// Une série est actualisée avant ses épisodes, donc sans durée. Dès qu'un épisode a été lu, on vérifie la série
/// (une seule fois pour toute la saison qui arrive).
/// </summary>
public sealed class IdentificationWatcher(ILibraryManager library, TitleIdentifier identifier, ILogger<IdentificationWatcher> logger)
    : IHostedService
{
    private readonly ConcurrentDictionary<Guid, byte> _pending = new();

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

    private void OnItemUpdated(object? sender, ItemChangeEventArgs e)
    {
        if (e.Item is Episode { RunTimeTicks: > 0 } episode && episode.Series is { } series
            && !TitleIdentifier.IsSettled(series) && identifier.Available && _pending.TryAdd(series.Id, 0))
        {
            _ = CheckLaterAsync(series);
        }
    }

    private async Task CheckLaterAsync(Series series)
    {
        try
        {
            // Laisse les autres épisodes du lot être lus : la durée type sera plus juste.
            await Task.Delay(TimeSpan.FromSeconds(20)).ConfigureAwait(false);
            if (await identifier.CheckAsync(series, null, CancellationToken.None).ConfigureAwait(false))
            {
                await series.UpdateToRepositoryAsync(MediaBrowser.Controller.Library.ItemUpdateType.MetadataEdit, CancellationToken.None).ConfigureAwait(false);
            }
        }
        catch (Exception e) when (e is HttpRequestException or IOException or InvalidOperationException)
        {
            logger.LogWarning(e, "Prisme : identification de la série « {Name} » impossible", series.Name);
        }
        finally
        {
            _pending.TryRemove(series.Id, out _);
        }
    }
}
