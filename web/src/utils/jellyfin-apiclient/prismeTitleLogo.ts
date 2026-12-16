import type { BaseItemDto } from '@jellyfin/sdk/lib/generated-client/models/base-item-dto';
import { ImageType } from '@jellyfin/sdk/lib/generated-client/models/image-type';
import type { ApiClient } from 'jellyfin-apiclient';

export function getPrismeTitleLogoUrl(apiClient: ApiClient, item: BaseItemDto) {
    const useSeriesLogo = item.Type === 'Episode' || item.Type === 'Season';
    const parentId = item.ParentLogoItemId;
    const seriesId = item.SeriesId;
    const parentIsSeries = !seriesId || parentId === seriesId;
    const ownLogo = item.ImageTags?.Logo;
    const id = (useSeriesLogo && seriesId) || (useSeriesLogo && parentId)
        || (ownLogo && item.Id) || parentId;
    const parentTag = parentIsSeries ? item.ParentLogoImageTag : undefined;
    const tag = useSeriesLogo ? parentTag : (ownLogo || item.ParentLogoImageTag);

    // Pour un épisode, Jellyfin ne renvoie pas toujours le tag du logo de la série.
    if (!id || (!tag && !useSeriesLogo)) return;
    return apiClient.getScaledImageUrl(id, {
        type: ImageType.Logo,
        tag: tag || undefined,
        maxWidth: 760,
        maxHeight: 236
    });
}

export function renderPrismeTitleLogo(target: HTMLElement, logoUrl?: string) {
    if (!logoUrl || !target.textContent?.trim()) return;
    const text = document.createElement('span');
    while (target.firstChild) text.appendChild(target.firstChild);

    const logo = document.createElement('img');
    logo.className = 'prismeTitleLogo';
    logo.alt = '';
    logo.hidden = true;
    logo.addEventListener('load', () => {
        if (logo.naturalWidth) {
            text.classList.add('clipForScreenReader');
            logo.hidden = false;
        }
    }, { once: true });
    logo.addEventListener('error', () => logo.remove(), { once: true });
    target.append(text, logo);
    logo.src = logoUrl;
}
