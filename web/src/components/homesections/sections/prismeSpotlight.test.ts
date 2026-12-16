import type { BaseItemDto } from '@jellyfin/sdk/lib/generated-client/models/base-item-dto';
import { BaseItemKind } from '@jellyfin/sdk/lib/generated-client/models/base-item-kind';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from 'jellyfin-apiclient';

import { carouselItems, dailyPick, dayNumber, loadPrismeSpotlight } from './prismeSpotlight';

const mocks = vi.hoisted(() => ({
    latest: vi.fn(),
    play: vi.fn()
}));
vi.mock('apps/legacy/features/libraries/api/useLatestMedia', () => ({ getLatestMediaQuery: () => 'latest' }));
vi.mock('components/alert', () => ({ default: vi.fn() }));
vi.mock('components/playback/playbackmanager', () => ({ playbackManager: { play: mocks.play } }));
vi.mock('components/router/appRouter', () => ({ appRouter: { getRouteUrl: (item: { Id: string }) => `#/details?id=${item.Id}` } }));
vi.mock('lib/globalize', () => ({ default: { translate: (key: string) => key } }));
vi.mock('lib/jellyfin-apiclient/ServerConnections', () => ({ default: { getApi: vi.fn() } }));
vi.mock('utils/query/queryClient', () => ({ queryClient: { fetchQuery: () => mocks.latest() } }));

const client = {
    serverId: () => 'server',
    getCurrentUserId: () => 'user',
    getScaledImageUrl: (id: string) => `/Items/${id}/Images/Backdrop/0`
} as unknown as ApiClient;

const movie = (id: string, extra = {}): BaseItemDto => ({ Id: id, Name: `Film ${id}`, Type: BaseItemKind.Movie, BackdropImageTags: ['tag'], ...extra });
const episode = (id: string): BaseItemDto => ({ Id: id, Name: `Épisode ${id}`, Type: BaseItemKind.Episode, SeriesName: 'Série' });
let slot: HTMLElement;

beforeEach(() => {
    vi.resetAllMocks();
    localStorage.clear();
    document.body.innerHTML = '<div id="slot"></div>';
    slot = document.querySelector('#slot')!;
});

describe('Film du jour (même règle que Prisme TV)', () => {
    const recent = [episode('e1'), movie('a'), movie('b'), movie('c')];

    it('garde le même film toute la journée', () => {
        expect(dailyPick(recent, { id: 'b', day: 5 }, 5)).toEqual({ id: 'b', day: 5 });
    });

    it('passe au film suivant le lendemain, en revenant au début', () => {
        expect(dailyPick(recent, { id: 'b', day: 5 }, 6)).toEqual({ id: 'c', day: 6 });
        expect(dailyPick(recent, { id: 'c', day: 6 }, 7)).toEqual({ id: 'a', day: 7 });
    });

    it('commence par le premier film et préfère les films aux épisodes', () => {
        expect(dailyPick(recent, undefined, 9)).toEqual({ id: 'a', day: 9 });
        expect(dailyPick([episode('e1'), episode('e2')], undefined, 9)).toEqual({ id: 'e1', day: 9 });
    });

    it('met le film du jour en tête et limite le carrousel à huit pages', () => {
        const many = Array.from({ length: 12 }, (_, i) => movie(String(i)));
        const pages = carouselItems(many, '5');
        expect(pages).toHaveLength(8);
        expect(pages[0].Id).toBe('5');
        expect(pages.filter(item => item.Id === '5')).toHaveLength(1);
    });

    it('change de jour à minuit, heure locale', () => {
        expect(dayNumber(new Date(2026, 11, 15, 23, 59))).toBe(dayNumber(new Date(2026, 11, 15, 0, 1)));
        expect(dayNumber(new Date(2026, 11, 16, 0, 0))).toBe(dayNumber(new Date(2026, 11, 15, 12)) + 1);
    });
});

describe('Carrousel de l’accueil', () => {
    it('affiche une page à la fois et change de page avec les flèches, les points et le clavier', async () => {
        mocks.latest.mockResolvedValue([movie('a'), movie('b'), movie('c')]);
        await loadPrismeSpotlight(slot, client, { Id: 'user' });
        const visible = () => [...slot.querySelectorAll<HTMLElement>('.prismeSpotlight-slide')].filter(s => !s.hidden).map(s => s.getAttribute('aria-label'));

        expect(slot.querySelectorAll('.prismeSpotlight-slide')).toHaveLength(3);
        expect(visible()).toEqual(['Film a']);

        slot.querySelector<HTMLButtonElement>('.prismeSpotlight-next')?.click();
        expect(visible()).toEqual(['Film b']);
        slot.querySelector<HTMLButtonElement>('.prismeSpotlight-previous')?.click();
        slot.querySelector<HTMLButtonElement>('.prismeSpotlight-previous')?.click();
        expect(visible()).toEqual(['Film c']);

        slot.querySelectorAll<HTMLButtonElement>('.prismeSpotlight-dot')[1].click();
        expect(visible()).toEqual(['Film b']);
        expect(slot.querySelectorAll('.prismeSpotlight-dot')[1].getAttribute('aria-current')).toBe('true');

        slot.querySelector('.prismeSpotlight')?.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }));
        expect(visible()).toEqual(['Film c']);
    });

    it('ne charge le fond d’une page qu’à son apparition', async () => {
        mocks.latest.mockResolvedValue([movie('a'), movie('b')]);
        await loadPrismeSpotlight(slot, client, { Id: 'user' });
        const arts = slot.querySelectorAll('img.prismeSpotlight-art');
        expect(arts[0].getAttribute('src')).toBe('/Items/a/Images/Backdrop/0');
        expect(arts[1].getAttribute('src')).toBeNull();
        slot.querySelector<HTMLButtonElement>('.prismeSpotlight-next')?.click();
        expect(arts[1].getAttribute('src')).toBe('/Items/b/Images/Backdrop/0');
    });

    it('garde le film du jour pour ce compte et ce serveur', async () => {
        mocks.latest.mockResolvedValue([movie('a'), movie('b')]);
        localStorage.setItem('prisme-daily|server|user', JSON.stringify({ id: 'b', day: dayNumber() }));
        await loadPrismeSpotlight(slot, client, { Id: 'user' });
        expect(slot.querySelector('.prismeSpotlight-slide:not([hidden])')?.getAttribute('aria-label')).toBe('Film b');
    });

    it('lit le film à sa position et propose sa fiche, sans HTML dans le résumé', async () => {
        mocks.latest.mockResolvedValue([movie('a', { Overview: '<b>Synopsis</b>', UserData: { PlaybackPositionTicks: 123 } })]);
        await loadPrismeSpotlight(slot, client, { Id: 'user' });
        expect(slot.querySelector('.prismeSpotlight-synopsis')?.textContent).toBe('<b>Synopsis</b>');
        expect(slot.querySelector('b')).toBeNull();
        expect(slot.querySelector('.prismeSpotlight-open')?.getAttribute('href')).toBe('#/details?id=a');
        // Une seule page : pas de flèches ni de points.
        expect(slot.querySelector('.prismeSpotlight-nav')).toBeNull();
        const button = slot.querySelector<HTMLButtonElement>('.prismeSpotlight-play');
        expect(button?.textContent).toBe('ButtonResume');
        button?.click();
        await vi.waitFor(() => expect(mocks.play).toHaveBeenCalledWith({ ids: ['a'], serverId: 'server', startPositionTicks: 123 }));
    });

    it('respecte les droits de lecture', async () => {
        mocks.latest.mockResolvedValue([movie('a')]);
        await loadPrismeSpotlight(slot, client, {
            Id: 'user',
            Policy: { AuthenticationProviderId: '', PasswordResetProviderId: '', EnableMediaPlayback: false }
        });
        expect(slot.querySelector('.prismeSpotlight-play')).toBeNull();
        expect(slot.querySelector('.prismeSpotlight-open')).not.toBeNull();
    });

    it('laisse la place aux rangées quand la médiathèque est vide', async () => {
        mocks.latest.mockResolvedValue([]);
        await loadPrismeSpotlight(slot, client, { Id: 'user' });
        expect(slot.children).toHaveLength(0);
    });

    it('ignore une réponse arrivée après la fermeture de l’accueil', async () => {
        mocks.latest.mockResolvedValue([movie('a')]);
        const pending = loadPrismeSpotlight(slot, client, { Id: 'user' });
        slot.remove();
        await pending;
        expect(slot.children).toHaveLength(0);
    });
});
