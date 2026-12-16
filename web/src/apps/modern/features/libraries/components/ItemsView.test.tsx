import React, { act } from 'react';
import { createRoot } from 'react-dom/client';
import { afterEach, expect, it, vi } from 'vitest';

import { getDefaultLibraryViewSettings } from 'apps/modern/features/libraries/utils/settings';
import { ItemKind } from 'types/base/models/item-kind';
import type { ItemDto } from 'types/base/models/item-dto';
import { LibraryTab } from 'types/libraryTab';
import ItemsView from './ItemsView';

const library = vi.hoisted(() => ({ current: {} as Record<string, unknown> }));
vi.mock('apps/modern/features/libraries/hooks/useLibrary', () => ({ useLibrary: () => library.current }));
vi.mock('@mui/material/Box', () => ({ default: 'div' }));
vi.mock('@mui/material/useMediaQuery', () => ({ default: () => false }));
vi.mock('components/cardbuilder/cardBuilder', () => ({ setCardData: vi.fn() }));
vi.mock('components/cardbuilder/Card/Card', () => ({ default: () => null }));
vi.mock('components/cardbuilder/Card/Cards', () => ({
    default: ({ items }: { items: ItemDto[] }) => items.map(item => <article key={item.Id}>{item.Name}</article>)
}));
vi.mock('components/common/NoItemsMessage', () => ({ default: () => null }));
vi.mock('components/listview/List/List', () => ({ default: () => null }));
vi.mock('components/listview/List/Lists', () => ({ default: () => null }));
vi.mock('components/loading/LoadingComponent', () => ({ default: () => null }));
vi.mock('elements/emby-itemscontainer/ItemsContainer', () => ({
    default: ({ children }: React.PropsWithChildren) => <div>{children}</div>
}));
vi.mock('hooks/useApi', () => ({ useApi: () => ({ user: { Id: 'user' } }) }));
vi.mock('lib/globalize', () => ({ default: { translate: (key: string) => key } }));
vi.mock('./AlphabetPicker', () => ({ default: () => null }));
vi.mock('./PrismeSagaCard', () => ({ default: () => null }));

afterEach(() => {
    vi.unstubAllGlobals();
});

const createItems = (count: number) => Array.from({ length: count }, (_, index) => ({
    Id: String(index),
    Type: ItemKind.Series,
    Name: String(index + 1)
}));

it('affiche les éléments au-delà de 100 lorsque le bas du catalogue entre dans la zone de défilement', async () => {
    let observerCallback: IntersectionObserverCallback;
    vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
    vi.stubGlobal('IntersectionObserver', class {
        constructor(callback: IntersectionObserverCallback) {
            observerCallback = callback;
        }

        observe() {
            // Le test déclenche l’intersection au moment du défilement.
        }

        disconnect() {
            // Aucun observateur natif n’est créé.
        }
    });
    const target = document.createElement('main');
    const root = createRoot(target);
    document.body.appendChild(target);
    const itemsResult = { data: { Items: createItems(100) }, hasNextPage: true, isPending: false, fetchNextPage: vi.fn() };
    library.current = {
        id: 'library',
        content: { viewType: LibraryTab.Series },
        viewSettings: getDefaultLibraryViewSettings(LibraryTab.Series),
        itemsResult
    };
    try {
        await act(() => root.render(<ItemsView />));
        expect(target.querySelectorAll('article')).toHaveLength(100);
        expect(target.querySelector('.prismeLibraryMore button')).not.toBeNull();

        await act(() => {
            observerCallback([{ isIntersecting: true } as IntersectionObserverEntry], {} as IntersectionObserver);
        });
        expect(itemsResult.fetchNextPage).toHaveBeenCalledOnce();

        itemsResult.data = { Items: createItems(152) };
        itemsResult.hasNextPage = false;
        await act(() => root.render(<ItemsView />));
        expect(target.querySelectorAll('article')).toHaveLength(152);
        expect(target.querySelector('article:last-child')?.textContent).toBe('152');
        expect(target.querySelector('.prismeLibraryMore button')).toBeNull();
    } finally {
        await act(() => root.unmount());
        target.remove();
    }
});
