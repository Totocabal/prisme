import type { BaseItemDto } from '@jellyfin/sdk/lib/generated-client/models/base-item-dto';
import { BaseItemKind } from '@jellyfin/sdk/lib/generated-client/models/base-item-kind';
import { ImageType } from '@jellyfin/sdk/lib/generated-client/models/image-type';
import { ItemFields } from '@jellyfin/sdk/lib/generated-client/models/item-fields';
import type { UserDto } from '@jellyfin/sdk/lib/generated-client/models/user-dto';
import type { ApiClient } from 'jellyfin-apiclient';

import { getLatestMediaQuery } from 'apps/legacy/features/libraries/api/useLatestMedia';
import alert from 'components/alert';
import { appRouter } from 'components/router/appRouter';
import globalize from 'lib/globalize';
import ServerConnections from 'lib/jellyfin-apiclient/ServerConnections';
import { getItemBackdropImageUrl } from 'utils/jellyfin-apiclient/backdropImage';
import { getPrismeTitleLogoUrl, renderPrismeTitleLogo } from 'utils/jellyfin-apiclient/prismeTitleLogo';
import { queryClient } from 'utils/query/queryClient';

import './prismeSpotlight.scss';

/** Huit pages au plus, comme sur Prisme TV et Prisme Mobile. */
const MAX_PAGES = 8;

/** Film mis en avant pour un jour donné, avec ce qu'il faut garder pour le lendemain. */
export interface DailyPick {
    id?: string
    day: number
}

/** Jour sous la forme AAAA × 1000 + quantième, comme dans les applis : change à minuit, heure locale. */
export function dayNumber(date = new Date()): number {
    const start = new Date(date.getFullYear(), 0, 0);
    const midnight = new Date(date.getFullYear(), date.getMonth(), date.getDate());
    return date.getFullYear() * 1000 + Math.round((midnight.getTime() - start.getTime()) / 86_400_000);
}

/**
 * Même règle que Prisme TV et Prisme Mobile : le film du jour ne bouge pas avant minuit, puis on passe
 * au suivant parmi les ajouts récents (les films d'abord) pour que l'accueil change chaque jour.
 */
export function dailyPick(recent: BaseItemDto[], saved: DailyPick | undefined, today: number): DailyPick {
    const featured = recent.slice(0, MAX_PAGES);
    const movies = featured.filter(item => item.Type === BaseItemKind.Movie);
    const candidates = movies.length ? movies : featured;
    if (saved?.day === today && recent.some(item => item.Id === saved.id)) return { id: saved.id, day: today };
    if (!candidates.length) return { day: today };
    const previous = candidates.findIndex(item => item.Id === saved?.id);
    let index = today % candidates.length;
    if (previous >= 0) index = (previous + 1) % candidates.length;
    else if (!saved?.id) index = 0;
    return { id: candidates[index].Id, day: today };
}

/** Le film du jour en tête, puis les autres ajouts récents. */
export function carouselItems(recent: BaseItemDto[], pickId: string | undefined): BaseItemDto[] {
    const daily = recent.find(item => item.Id === pickId);
    if (!daily) return recent.slice(0, MAX_PAGES);
    return [daily, ...recent.filter(item => item.Id !== daily.Id).slice(0, MAX_PAGES - 1)];
}

function storageKey(serverId: string, userId: string) {
    return `prisme-daily|${serverId}|${userId}`;
}

function readPick(key: string): DailyPick | undefined {
    try {
        const value = JSON.parse(localStorage.getItem(key) || 'null') as DailyPick | null;
        return value && typeof value.day === 'number' ? value : undefined;
    } catch {
        return undefined;
    }
}

function savePick(key: string, pick: DailyPick) {
    try {
        localStorage.setItem(key, JSON.stringify(pick));
    } catch {
        // Stockage plein ou interdit : le film du jour sera simplement recalculé.
    }
}

function playButton(item: BaseItemDto, serverId: string) {
    const itemId = item.Id || '';
    const startPositionTicks = item.UserData?.PlaybackPositionTicks || 0;
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'prismeSpotlight-play';
    const icon = document.createElement('span');
    icon.className = 'material-icons play_arrow';
    icon.setAttribute('aria-hidden', 'true');
    button.append(icon, globalize.translate(startPositionTicks ? 'ButtonResume' : 'Play'));
    button.addEventListener('click', async () => {
        if (button.getAttribute('aria-busy') === 'true') return;
        button.setAttribute('aria-busy', 'true');
        try {
            const { playbackManager } = await import('components/playback/playbackmanager');
            await playbackManager.play({ ids: [itemId], serverId, startPositionTicks });
        } catch (error) {
            console.error('Prisme: erreur de lecture', error);
            void alert({
                title: globalize.translate('HeaderPlaybackError'),
                text: globalize.translate('UnknownError')
            });
        } finally {
            button.removeAttribute('aria-busy');
        }
    });
    return button;
}

function renderSlide(apiClient: ApiClient, item: BaseItemDto, allowPlayback: boolean) {
    const serverId = apiClient.serverId();
    const href = appRouter.getRouteUrl(item, { serverId, context: 'home' });
    const slide = document.createElement('article');
    slide.className = 'prismeSpotlight-slide';
    slide.setAttribute('aria-roledescription', 'slide');
    slide.setAttribute('aria-label', item.Name || '');

    const backdrop = getItemBackdropImageUrl(apiClient, item, { maxWidth: 1600, quality: 85 });
    if (backdrop) {
        const art = document.createElement('img');
        art.className = 'prismeSpotlight-art';
        art.alt = '';
        // Les fonds des pages suivantes ne se chargent qu'à leur première apparition.
        art.dataset.src = backdrop;
        art.addEventListener('error', () => art.remove(), { once: true });
        slide.append(art);
    }

    const content = document.createElement('div');
    content.className = 'prismeSpotlight-content';

    const heading = document.createElement('h2');
    const link = document.createElement('a');
    link.href = href;
    link.textContent = item.SeriesName || item.Name || '';
    renderPrismeTitleLogo(link, getPrismeTitleLogoUrl(apiClient, item));
    heading.append(link);
    content.append(heading);

    const metadata = [item.SeriesName ? item.Name : item.ProductionYear, item.OfficialRating].filter(Boolean).join(' · ');
    if (metadata) {
        const details = document.createElement('p');
        details.className = 'prismeSpotlight-meta';
        details.textContent = metadata;
        content.append(details);
    }

    if (item.Overview) {
        const synopsis = document.createElement('p');
        synopsis.className = 'prismeSpotlight-synopsis';
        synopsis.textContent = item.Overview;
        content.append(synopsis);
    }

    const actions = document.createElement('div');
    actions.className = 'prismeSpotlight-actions';
    if (allowPlayback && (item.Type === BaseItemKind.Movie || item.Type === BaseItemKind.Episode)) {
        actions.append(playButton(item, serverId));
    }
    const open = document.createElement('a');
    open.className = 'prismeSpotlight-open';
    open.href = href;
    open.textContent = globalize.translate('PrismeSpotlightOpen');
    actions.append(open);
    content.append(actions);

    slide.append(content);
    return slide;
}

function navButton(direction: 'previous' | 'next') {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = `prismeSpotlight-nav prismeSpotlight-${direction}`;
    button.setAttribute('aria-label', globalize.translate(direction === 'previous' ? 'Previous' : 'Next'));
    const icon = document.createElement('span');
    // Le picto flèche de Prisme remplace arrow_forward ; retourné pour « Précédent ».
    icon.className = 'material-icons arrow_forward';
    if (direction === 'previous') icon.classList.add('prismeIconFlip');
    icon.setAttribute('aria-hidden', 'true');
    button.append(icon);
    return button;
}

function renderCarousel(slot: HTMLElement, apiClient: ApiClient, items: BaseItemDto[], allowPlayback: boolean) {
    const hero = document.createElement('section');
    hero.className = 'prismeSpotlight';
    hero.setAttribute('aria-roledescription', 'carousel');
    hero.setAttribute('aria-label', globalize.translate('PrismeSpotlight'));

    const slides = items.map(item => renderSlide(apiClient, item, allowPlayback));
    hero.append(...slides);

    const dots: HTMLButtonElement[] = [];
    let current = 0;
    const show = (index: number) => {
        current = (index + slides.length) % slides.length;
        slides.forEach((slide, i) => {
            const active = i === current;
            slide.hidden = !active;
            const art = slide.querySelector<HTMLImageElement>('.prismeSpotlight-art');
            if (active && art?.dataset.src) {
                art.src = art.dataset.src;
                delete art.dataset.src;
            }
        });
        dots.forEach((dot, i) => {
            dot.setAttribute('aria-current', i === current ? 'true' : 'false');
        });
    };

    if (slides.length > 1) {
        const previous = navButton('previous');
        const next = navButton('next');
        previous.addEventListener('click', () => show(current - 1));
        next.addEventListener('click', () => show(current + 1));

        const pager = document.createElement('div');
        pager.className = 'prismeSpotlight-dots';
        slides.forEach((_, i) => {
            const dot = document.createElement('button');
            dot.type = 'button';
            dot.className = 'prismeSpotlight-dot';
            dot.setAttribute('aria-label', globalize.translate('PrismeSpotlightPage', i + 1, slides.length));
            dot.addEventListener('click', () => show(i));
            dots.push(dot);
            pager.append(dot);
        });

        // Gauche / Droite changent de page quand le focus est dans le carrousel, comme à la télécommande.
        hero.addEventListener('keydown', event => {
            if (event.altKey || event.ctrlKey || event.metaKey) return;
            if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
                event.preventDefault();
                show(current + (event.key === 'ArrowLeft' ? -1 : 1));
            }
        });

        hero.append(previous, next, pager);
    }

    show(0);
    slot.appendChild(hero);
}

export async function loadPrismeSpotlight(slot: HTMLElement, apiClient: ApiClient, user: UserDto) {
    try {
        const serverId = apiClient.serverId();
        const userId = user.Id || apiClient.getCurrentUserId();
        const api = ServerConnections.getApi(serverId);
        const recent = await queryClient.fetchQuery(getLatestMediaQuery(api, {
            userId,
            limit: 16,
            fields: [ItemFields.Overview],
            enableUserData: true,
            imageTypeLimit: 1,
            enableImageTypes: [ImageType.Backdrop, ImageType.Primary, ImageType.Logo],
            includeItemTypes: [BaseItemKind.Movie, BaseItemKind.Episode],
            groupItems: true
        }));

        if (!slot.isConnected || !recent?.length) return;

        const key = storageKey(serverId, userId);
        const pick = dailyPick(recent, readPick(key), dayNumber());
        savePick(key, pick);
        renderCarousel(slot, apiClient, carouselItems(recent, pick.id), user.Policy?.EnableMediaPlayback !== false);
    } catch (error) {
        // Les rangées ordinaires restent disponibles si la mise en avant échoue.
        console.warn('Prisme: mise en avant indisponible', error);
    }
}
