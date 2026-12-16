import React, { act } from 'react';
import { createRoot } from 'react-dom/client';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';

// Ce test reste hors de routes/ : tout fichier placé là-bas est embarqué dans le build.
import PrismeSagaPage from 'apps/modern/routes/prisme-saga';
import { ItemKind } from 'types/base/models/item-kind';
import type { ItemDto } from 'types/base/models/item-dto';

const state = vi.hoisted(() => ({
    data: {} as { Items?: ItemDto[] },
    isPending: true,
    hideView: vi.fn()
}));
vi.mock('components/autoFocuser', () => ({ default: { autoFocus: vi.fn() } }));
vi.mock('components/viewManager/viewManager', () => ({ default: { hideView: state.hideView } }));
vi.mock('components/cardbuilder/Card/Cards', () => ({
    default: ({ items }: Readonly<{ items: ItemDto[] }>) => items.map(item => <article key={item.Id}>{item.Name}</article>)
}));
vi.mock('components/loading/LoadingComponent', () => ({ default: () => <div role='status'>Chargement</div> }));
vi.mock('components/common/NoItemsMessage', () => ({ default: () => null }));
vi.mock('elements/emby-itemscontainer/ItemsContainer', () => ({
    default: ({ children }: React.PropsWithChildren) => <div>{children}</div>
}));
vi.mock('hooks/useFetchItems', () => ({
    useGetItems: () => ({ data: state.data, isPending: state.isPending, isError: false })
}));
vi.mock('lib/globalize', () => ({ default: { translate: (key: string) => key } }));

afterEach(() => {
    vi.unstubAllGlobals();
});

it('masque la fiche du film dès le retour à la saga, même si les films chargent encore', async () => {
    vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
    const previousDetail = document.createElement('div');
    previousDetail.id = 'itemDetailPage';
    document.body.appendChild(previousDetail);
    state.hideView.mockImplementation(() => previousDetail.classList.add('hide'));

    const target = document.createElement('main');
    const root = createRoot(target);
    document.body.appendChild(target);
    const page = () => (
        <MemoryRouter initialEntries={['/prisme-saga?parentId=library&saga=42']}>
            <PrismeSagaPage />
        </MemoryRouter>
    );
    try {
        await act(() => root.render(page()));
        expect(previousDetail.classList.contains('hide')).toBe(true);
        expect(target.querySelector('#prismeSagaPage [role=status]')).not.toBeNull();

        state.isPending = false;
        state.data = { Items: [{ Id: 'film', Name: 'Film de la saga', Type: ItemKind.Movie, ProviderIds: { TmdbCollection: '42' } }] };
        await act(() => root.render(page()));
        expect(target.querySelector('#prismeSagaPage article')?.textContent).toBe('Film de la saga');
        expect(previousDetail.classList.contains('hide')).toBe(true);
    } finally {
        await act(() => root.unmount());
        target.remove();
        previousDetail.remove();
    }
});
