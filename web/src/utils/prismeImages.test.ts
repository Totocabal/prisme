import type { ApiClient } from 'jellyfin-apiclient';
import { describe, expect, it, vi } from 'vitest';

import { canSearchImages, getPreferredKind, getSearchedImageType, searchImageTitles } from './prismeImages';

const client = (getJSON: () => Promise<unknown>) => ({
    getUrl: vi.fn((path: string) => path),
    getJSON: vi.fn(getJSON)
}) as unknown as ApiClient;

describe('Recherche d’images Prisme', () => {
    it('propose d’abord le genre de la fiche', () => {
        expect(getPreferredKind('BoxSet')).toBe('collection');
        expect(getPreferredKind('Season')).toBe('tv');
        expect(getPreferredKind('Movie')).toBe('movie');
    });

    it('cherche une image large pour un épisode', () => {
        expect(getSearchedImageType('Episode', 'Primary')).toBe('Thumb');
        expect(getSearchedImageType('Movie', 'Primary')).toBe('Primary');
    });

    it('reste masquée sans plugin, sans clé ou sans droit', async () => {
        expect(await canSearchImages(client(() => Promise.resolve({ Available: true })))).toBe(true);
        expect(await canSearchImages(client(() => Promise.resolve({ Available: false })))).toBe(false);
        expect(await canSearchImages(client(() => Promise.reject(new Error('404'))))).toBe(false);
    });

    it('transmet le texte et le genre préféré', async () => {
        const api = client(() => Promise.resolve({ Items: [] }));
        await searchImageTitles(api, 'Alien & co', 'BoxSet');
        expect(api.getUrl).toHaveBeenCalledWith('Prisme/Images/Titles', { query: 'Alien & co', preferredKind: 'collection' });
    });
});
