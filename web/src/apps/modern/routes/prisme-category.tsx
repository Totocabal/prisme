import { ItemFields } from '@jellyfin/sdk/lib/generated-client/models/item-fields';
import { ItemSortBy } from '@jellyfin/sdk/lib/generated-client/models/item-sort-by';
import { getLibraryApi } from '@jellyfin/sdk/lib/utils/api/library-api';
import { useQuery } from '@tanstack/react-query';
import React, { useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';

import Cards from 'components/cardbuilder/Card/Cards';
import { CardShape } from 'components/cardbuilder/utils/shape';
import NoItemsMessage from 'components/common/NoItemsMessage';
import Loading from 'components/loading/LoadingComponent';
import Page from 'components/Page';
import ItemsContainer from 'elements/emby-itemscontainer/ItemsContainer';
import { usePrismeCategories } from 'hooks/api/usePrismeCategories';
import { useUserViews } from 'hooks/api/useUserViews';
import { useApi } from 'hooks/useApi';
import globalize from 'lib/globalize';
import { itemTypesOf, librariesOf } from 'lib/prisme/categories';

/** Catégorie Prisme qui réunit plusieurs médiathèques (ou une partie d'une médiathèque mixte) : une grille triée par titre. */
export default function PrismeCategoryPage() {
    const [ params ] = useSearchParams();
    const id = params.get('id') ?? '';
    const { api, user } = useApi();
    const { data: categoryList, isPending: categoriesPending } = usePrismeCategories();
    const { data: views } = useUserViews({ userId: user?.Id });

    const category = categoryList?.Categories.find(c => c.Id === id);
    const libraries = useMemo(
        () => (category ? librariesOf(category, views?.Items ?? []) : []),
        [ category, views ]
    );

    const { data: items, isPending, isError } = useQuery({
        queryKey: [ 'PrismeCategoryItems', user?.Id, id, category?.Content, libraries.map(l => l.Id) ],
        queryFn: async ({ signal }) => {
            const pages = await Promise.all(libraries.map(library => getLibraryApi(api!).getItems({
                userId: user!.Id,
                parentId: library.Id!,
                recursive: true,
                includeItemTypes: itemTypesOf(category!.Content),
                sortBy: [ ItemSortBy.SortName ],
                fields: [ ItemFields.PrimaryImageAspectRatio, ItemFields.SortName ],
                enableTotalRecordCount: false
            }, { signal })));
            const seen = new Set<string>();
            return pages.flatMap(page => page.data.Items ?? [])
                .filter(item => item.Id && !seen.has(item.Id) && !!seen.add(item.Id))
                .sort((a, b) => (a.SortName ?? a.Name ?? '').localeCompare(b.SortName ?? b.Name ?? '', 'fr'));
        },
        enabled: !!api && !!user?.Id && !!category && libraries.length > 0
    });

    const title = category?.Name ?? globalize.translate('HeaderLibraries');
    let content;
    if (categoriesPending || (category && libraries.length > 0 && isPending)) {
        content = <Loading />;
    } else if (!category || libraries.length === 0) {
        content = <NoItemsMessage message='MessageNoItemsAvailable' />;
    } else if (isError) {
        content = <p role='alert'>{globalize.translate('UnknownError')}</p>;
    } else if (!items?.length) {
        content = <NoItemsMessage message='MessageNoItemsAvailable' />;
    } else {
        content = (
            <ItemsContainer className='padded-left padded-right vertical-wrap'>
                <Cards items={items} cardOptions={{ shape: CardShape.Portrait, showTitle: true, showYear: true, overlayPlayButton: true }} />
            </ItemsContainer>
        );
    }

    return (
        <Page
            id='prismeCategoryPage'
            title={title}
            className='mainAnimatedPage libraryPage noSecondaryNavPage padded-bottom-page'
        >
            <h1 className='padded-left padded-right'>{title}</h1>
            {content}
        </Page>
    );
}
