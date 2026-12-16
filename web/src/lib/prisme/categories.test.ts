import { describe, expect, it } from 'vitest';

import { iconOf, singleNativeLibrary, librariesOf, moveItem, type PrismeCategory, unclassifiedLibraries, webCategories } from './categories';

const category = (over: Partial<PrismeCategory>): PrismeCategory => ({
    Id: 'c', Name: 'Films', Icon: 'films', Content: 'Movies', LibraryIds: [],
    ShowOnTv: true, ShowOnMobile: true, ShowOnWeb: true, ...over
});

const views = [ { Id: 'aaaa', Name: 'Films' }, { Id: 'bbbb', Name: 'Séries' } ];

describe('categories', () => {
    it('garde l\'ordre de la catégorie et ignore les médiathèques inaccessibles', () => {
        const films = category({ LibraryIds: [ 'BBBB', 'zzzz', 'aa-aa' ] });
        expect(librariesOf(films, views).map(v => v.Name)).toEqual([ 'Séries', 'Films' ]);
    });

    it('masque une catégorie cachée sur le Web ou sans médiathèque accessible', () => {
        const list = [
            category({ Id: '1', LibraryIds: [ 'aaaa' ] }),
            category({ Id: '2', LibraryIds: [ 'aaaa' ], ShowOnWeb: false }),
            category({ Id: '3', LibraryIds: [ 'zzzz' ] })
        ];
        expect(webCategories(list, views).map(c => c.Id)).toEqual([ '1' ]);
    });

    it('signale les médiathèques rangées nulle part', () => {
        const list = [ category({ LibraryIds: [ 'aaaa' ] }) ];
        expect(unclassifiedLibraries(list, [ { ItemId: 'aaaa' }, { ItemId: 'bb-bb' } ])).toEqual([ { ItemId: 'bb-bb' } ]);
    });

    it('déplace un élément sans toucher la liste d\'origine', () => {
        const list = [ 'a', 'b', 'c' ];
        expect(moveItem(list, 0, 2)).toEqual([ 'b', 'c', 'a' ]);
        expect(moveItem(list, 2, 0)).toEqual([ 'c', 'a', 'b' ]);
        expect(moveItem(list, 0, 5)).toEqual(list);
        expect(list).toEqual([ 'a', 'b', 'c' ]);
    });

    it('remplace un picto inconnu par le dossier', () => {
        expect(iconOf({ Icon: 'films' })).toBe('films');
        expect(iconOf({ Icon: 'inconnu' })).toBe('folder');
    });

    it('ouvre directement une médiathèque seule et du bon type', () => {
        const films = category({ Content: 'Movies' });
        const movies = { Id: 'a', CollectionType: 'movies' } as const;
        expect(singleNativeLibrary(films, [ movies ])).toBe(movies);
        expect(singleNativeLibrary(films, [ { Id: 'b', CollectionType: 'tvshows' } ])).toBeUndefined();
        expect(singleNativeLibrary(films, [ movies, movies ])).toBeUndefined();
    });
});
