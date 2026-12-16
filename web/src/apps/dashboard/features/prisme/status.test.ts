import { describe, expect, it } from 'vitest';

import { lowestFreeSpace, nowPlaying } from './status';

const folder = (free: number, used: number) => ({ Path: '/', FreeSpace: free, UsedSpace: used, StorageType: '', DeviceId: '' });

describe('lowestFreeSpace', () => {
    it('retient le disque qui a le moins de place', () => {
        const storage = {
            ProgramDataFolder: folder(500, 100),
            Libraries: [
                { Id: '1', Name: 'Films', Folders: [ folder(80, 920) ] },
                { Id: '2', Name: 'Séries', Folders: [ folder(300, 700) ] }
            ]
        };
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        expect(lowestFreeSpace(storage as any)).toEqual({ library: 'Films', free: 80, total: 1000 });
    });

    it('ignore les dossiers sans mesure', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        expect(lowestFreeSpace({ ProgramDataFolder: folder(-1, -1), Libraries: [] } as any)).toBeUndefined();
    });
});

describe('nowPlaying', () => {
    it('ne garde que les lectures et nomme les épisodes avec leur série', () => {
        expect(nowPlaying([
            { Id: 'a', DeviceName: 'Sony', NowPlayingItem: { Name: 'Pilote', SeriesName: 'Nord' }, PlayState: { IsPaused: true } },
            { Id: 'b', DeviceName: 'Chrome' },
            { Id: 'c', DeviceName: 'TCL', NowPlayingItem: { Name: 'Horizon' } }
        ])).toEqual([
            { id: 'a', device: 'Sony', title: 'Nord · Pilote', paused: true },
            { id: 'c', device: 'TCL', title: 'Horizon', paused: false }
        ]);
    });
});
