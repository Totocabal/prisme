import type { BaseItemDto } from '@jellyfin/sdk/lib/generated-client/models/base-item-dto';
import { BaseItemKind } from '@jellyfin/sdk/lib/generated-client/models/base-item-kind';

import type { PrismeIconName } from 'components/prisme/PrismeIcon';

/** Ce qu'une catégorie montre de ses médiathèques. */
export type CategoryContent = 'Movies' | 'Shows' | 'Both';

/** Catégorie des applis Prisme, telle que la sert le plugin (/Prisme/Categories). */
export interface PrismeCategory {
    Id: string
    Name: string
    Icon: string
    Content: CategoryContent
    LibraryIds: string[]
    ShowOnTv: boolean
    ShowOnMobile: boolean
    ShowOnWeb: boolean
}

export interface PrismeCategoryList {
    /** Vrai tant que l'administrateur n'a rien enregistré : la liste suit les médiathèques. */
    IsDefault: boolean
    Categories: PrismeCategory[]
}

/** Pictos proposés pour une catégorie : ceux qui désignent un contenu, pas une page d'administration. */
export const CATEGORY_ICONS: PrismeIconName[] = [
    'films', 'shows', 'youth', 'sagas', 'mixed', 'trailers', 'music', 'music-videos',
    'photos', 'books', 'live-tv', 'playlists', 'favorites', 'recommendations', 'home', 'folder'
];

export const iconOf = (category: Pick<PrismeCategory, 'Icon'>): PrismeIconName =>
    (CATEGORY_ICONS as string[]).includes(category.Icon) ? category.Icon as PrismeIconName : 'folder';

/** Même forme que les identifiants de /UserViews : sans tiret, en minuscules. */
export const normalizeId = (id: string) => id.replace(/-/g, '').toLowerCase();

export const itemTypesOf = (content: CategoryContent): BaseItemKind[] => {
    if (content === 'Movies') return [ BaseItemKind.Movie ];
    if (content === 'Shows') return [ BaseItemKind.Series ];
    return [ BaseItemKind.Movie, BaseItemKind.Series ];
};

/** Médiathèques de la catégorie que l'utilisateur peut ouvrir, dans l'ordre de la catégorie. */
export const librariesOf = (category: PrismeCategory, views: readonly BaseItemDto[]): BaseItemDto[] => {
    const byId = new Map(views.filter(view => view.Id).map(view => [ normalizeId(view.Id!), view ]));
    return category.LibraryIds
        .map(id => byId.get(normalizeId(id)))
        .filter((view): view is BaseItemDto => !!view);
};

/** Catégories du Web que l'utilisateur peut ouvrir : une catégorie sans médiathèque accessible disparaît. */
export const webCategories = (categories: readonly PrismeCategory[], views: readonly BaseItemDto[]) =>
    categories.filter(category => category.ShowOnWeb && librariesOf(category, views).length > 0);

/** Médiathèques rangées nulle part : l'administration les signale. */
export const unclassifiedLibraries = <T extends { ItemId?: string | null }>(
    categories: readonly PrismeCategory[], libraries: readonly T[]
) => {
    const used = new Set(categories.flatMap(category => category.LibraryIds.map(normalizeId)));
    return libraries.filter(library => library.ItemId && !used.has(normalizeId(library.ItemId)));
};

/** Déplace un élément d'une position à une autre, sans modifier la liste reçue. */
export const moveItem = <T>(list: readonly T[], from: number, to: number): T[] => {
    if (from === to || from < 0 || to < 0 || from >= list.length || to >= list.length) return [ ...list ];
    const next = [ ...list ];
    const [ moved ] = next.splice(from, 1);
    next.splice(to, 0, moved);
    return next;
};

/**
 * Médiathèque à ouvrir directement : une seule, et dont le type correspond au contenu de la catégorie.
 * Sa page Jellyfin (suggestions, genres, filtres) vaut mieux qu'une simple grille ; sinon, page de catégorie.
 */
export const singleNativeLibrary = (category: PrismeCategory, libraries: readonly BaseItemDto[]) => {
    if (libraries.length !== 1) return undefined;
    const library = libraries[0];
    const type = library.CollectionType?.toLowerCase();
    if (category.Content === 'Movies' && type === 'movies') return library;
    if (category.Content === 'Shows' && type === 'tvshows') return library;
    if (category.Content === 'Both' && (!type || type === 'mixed')) return library;
    return undefined;
};
