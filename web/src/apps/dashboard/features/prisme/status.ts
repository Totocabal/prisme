import type { SessionInfoDto } from '@jellyfin/sdk/lib/generated-client/models/session-info-dto';
import type { SystemStorageDto } from '@jellyfin/sdk/lib/generated-client/models/system-storage-dto';

export interface DiskSpace {
    /** Bibliothèque concernée, ou null pour les données du serveur. */
    library: string | null
    free: number
    total: number
}

/** Le disque le plus plein entre les données du serveur et les dossiers des bibliothèques : c'est lui qui bloquera. */
export const lowestFreeSpace = (storage?: SystemStorageDto): DiskSpace | undefined => {
    if (!storage) return undefined;
    const candidates: DiskSpace[] = [];
    const add = (library: string | null, free?: number, used?: number) => {
        if (typeof free !== 'number' || free < 0 || typeof used !== 'number' || used < 0) return;
        candidates.push({ library, free, total: free + used });
    };
    add(null, storage.ProgramDataFolder?.FreeSpace, storage.ProgramDataFolder?.UsedSpace);
    for (const library of storage.Libraries ?? []) {
        for (const folder of library.Folders ?? []) add(library.Name, folder.FreeSpace, folder.UsedSpace);
    }
    candidates.sort((a, b) => a.free - b.free);
    return candidates[0];
};

export interface NowPlaying {
    id: string
    device: string
    title: string
    paused: boolean
}

/** Ce qui se regarde en ce moment, appareil par appareil. */
export const nowPlaying = (sessions?: readonly SessionInfoDto[]): NowPlaying[] => (sessions ?? [])
    .filter(session => session.NowPlayingItem)
    .map(session => {
        const item = session.NowPlayingItem!;
        const title = item.SeriesName ? `${item.SeriesName} · ${item.Name ?? ''}` : item.Name ?? '';
        return {
            id: session.Id ?? session.DeviceId ?? title,
            device: session.DeviceName ?? session.Client ?? '',
            title,
            paused: Boolean(session.PlayState?.IsPaused)
        };
    });
