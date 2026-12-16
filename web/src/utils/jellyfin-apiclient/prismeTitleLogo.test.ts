import type { ApiClient } from 'jellyfin-apiclient';
import { expect, it, vi } from 'vitest';
import { getPrismeTitleLogoUrl, renderPrismeTitleLogo } from './prismeTitleLogo';

it('utilise le logo de la série pour un épisode', () => {
    const getScaledImageUrl = vi.fn();
    const api = { getScaledImageUrl } as unknown as ApiClient;
    getPrismeTitleLogoUrl(api, {
        Id: 'episode', Type: 'Episode', SeriesId: 'series', ParentLogoItemId: 'series', ParentLogoImageTag: 'logo'
    });
    expect(getScaledImageUrl).toHaveBeenCalledWith('series', expect.objectContaining({ type: 'Logo', tag: 'logo' }));
});

it('garde le titre texte si le chargement du logo échoue', () => {
    const heading = document.createElement('h1');
    heading.textContent = 'Mon film';
    renderPrismeTitleLogo(heading, '/missing.png');
    const logo = heading.querySelector('img')!;
    expect(logo.hidden).toBe(true);
    logo.dispatchEvent(new Event('error'));
    expect(heading.querySelector('img')).toBeNull();
    expect(heading.textContent).toBe('Mon film');
    expect(heading.querySelector('.clipForScreenReader')).toBeNull();
});
