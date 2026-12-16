import { describe, expect, it } from 'vitest';

import { ItemKind } from 'types/base/models/item-kind';
import type { ItemDto } from 'types/base/models/item-dto';
import { getNextLibraryOffset } from './libraryPagination';
import { groupPrismeMovies, orderPrismeMovies } from './prismeSagas';

const movie = (id: string, year: number, saga?: string): ItemDto => ({
    Id: id,
    Type: ItemKind.Movie,
    Name: id,
    ProductionYear: year,
    ProviderIds: saga ? { tmdbcollection: saga } : {}
});

describe('Sagas Prisme', () => {
    it('regroupe les films d’une même saga même quand ils sont séparés de plus de 100 entrées', () => {
        const first = movie('original', 1990, '42');
        const sequel = movie('suite', 2010, '042');
        const other = Array.from({ length: 105 }, (_, index) => movie(`film-${index}`, 2000));
        const native = { Id: 'native', Type: ItemKind.BoxSet };
        expect(groupPrismeMovies([sequel, native, ...other, first])).toEqual([
            { sagaId: '42', cover: first }, native, ...other
        ]);
    });

    it('garde les films isolés et les collections Jellyfin existantes', () => {
        const isolated = movie('isolé', 2000, '71');
        const native = { Id: 'native', Type: ItemKind.BoxSet, ProviderIds: { TmdbCollection: '71' } };
        expect(groupPrismeMovies([isolated, native])).toEqual([isolated, native]);
    });

    it('utilise la date de sortie, déduplique et ignore les autres types de média', () => {
        const first = { ...movie('a', 2000), PremiereDate: '2000-01-03T00:00:00Z' };
        const second = { ...movie('b', 2000), PremiereDate: '2000-03-02T00:00:00Z' };
        expect(orderPrismeMovies([second, first, second, { Id: 'series', Type: ItemKind.Series }])).toEqual([first, second]);
    });
});

describe('Défilement des bibliothèques', () => {
    it('passe au 101e élément, y compris si le lot est plus court que demandé', () => {
        expect(getNextLibraryOffset(0, 100, 100, 251)).toBe(100);
        expect(getNextLibraryOffset(100, 50, 100, 251)).toBe(150);
        expect(getNextLibraryOffset(200, 51, 100, 251)).toBeUndefined();
    });

    it('s’arrête sur un lot vide ou lorsqu’une requête renvoie toute la bibliothèque', () => {
        expect(getNextLibraryOffset(100, 0, 100, 300)).toBeUndefined();
        expect(getNextLibraryOffset(0, 251, undefined, 251)).toBeUndefined();
        expect(getNextLibraryOffset(0, 100, 100)).toBe(100);
    });
});
