import type { ApiClient } from 'jellyfin-apiclient';

/** Un titre TMDb trouvé par le plugin Prisme. */
export interface PrismeImageTitle {
    Kind: 'movie' | 'tv' | 'collection';
    Id: number;
    Name: string;
    Year?: number | null;
}

/** Le genre de titre à proposer en premier selon la fiche modifiée. */
export function getPreferredKind(itemType?: string) {
    switch (itemType) {
        case 'BoxSet':
            return 'collection';
        case 'Series':
        case 'Season':
        case 'Episode':
            return 'tv';
        default:
            return 'movie';
    }
}

/** Le visuel principal d'un épisode est une image large, pas une affiche. */
export function getSearchedImageType(itemType: string | undefined, imageType: string) {
    return itemType === 'Episode' && imageType === 'Primary' ? 'Thumb' : imageType;
}

/** Sans le plugin Prisme, sans clé TMDb ou sans droit de modification, la recherche n'est pas proposée. */
export async function canSearchImages(apiClient: ApiClient): Promise<boolean> {
    try {
        const status = await apiClient.getJSON(apiClient.getUrl('Prisme/Images'));
        return status?.Available === true;
    } catch {
        return false;
    }
}

export async function searchImageTitles(apiClient: ApiClient, query: string, itemType?: string): Promise<PrismeImageTitle[]> {
    const result = await apiClient.getJSON(apiClient.getUrl('Prisme/Images/Titles', {
        query,
        preferredKind: getPreferredKind(itemType)
    }));
    return result.Items;
}

export function getTitleImages(apiClient: ApiClient, titleKey: string, options: Record<string, unknown>) {
    return apiClient.getJSON(apiClient.getUrl(`Prisme/Images/Titles/${titleKey}`, options));
}
