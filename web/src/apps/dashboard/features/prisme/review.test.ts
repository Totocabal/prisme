import { describe, expect, it } from 'vitest';

import { countByIssue, findReviewEntries, issuesOf } from './review';

const complete = { ImageTags: { Primary: 'p', Logo: 'l' }, BackdropImageTags: [ 'b' ] };

describe('issuesOf', () => {
    it('ne signale rien pour une fiche complète', () => {
        expect(issuesOf({ Type: 'Movie', ...complete })).toEqual([]);
    });

    it('signale chaque image manquante', () => {
        expect(issuesOf({ Type: 'Series', ImageTags: {}, BackdropImageTags: [] })).toEqual([ 'logo', 'poster', 'backdrop' ]);
    });

    it("n'exige pas de logo pour une saga", () => {
        expect(issuesOf({ Type: 'BoxSet', ImageTags: { Primary: 'p' }, BackdropImageTags: [ 'b' ] })).toEqual([]);
    });

    it('accepte une fiche sans champs d’images', () => {
        expect(issuesOf({ Type: 'Movie' })).toEqual([ 'logo', 'poster', 'backdrop' ]);
    });
});

describe('findReviewEntries', () => {
    it('écarte les fiches complètes et trie par nom', () => {
        const entries = findReviewEntries([
            { Name: 'Zodiac', Type: 'Movie', ImageTags: { Primary: 'p' } },
            { Name: 'Alien', Type: 'Movie', ...complete },
            { Name: 'Éclipse', SortName: 'eclipse', Type: 'Movie', ImageTags: {} }
        ]);
        expect(entries.map(e => e.item.Name)).toEqual([ 'Éclipse', 'Zodiac' ]);
        expect(countByIssue(entries)).toEqual({ logo: 2, poster: 1, backdrop: 2 });
    });
});
