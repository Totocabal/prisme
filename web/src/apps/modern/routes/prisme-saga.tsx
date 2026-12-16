import { BaseItemKind } from '@jellyfin/sdk/lib/generated-client/models/base-item-kind';
import { ImageType } from '@jellyfin/sdk/lib/generated-client/models/image-type';
import { ItemFields } from '@jellyfin/sdk/lib/generated-client/models/item-fields';
import React from 'react';
import { useSearchParams } from 'react-router-dom';

import Cards from 'components/cardbuilder/Card/Cards';
import { CardShape } from 'components/cardbuilder/utils/shape';
import NoItemsMessage from 'components/common/NoItemsMessage';
import Loading from 'components/loading/LoadingComponent';
import Page from 'components/Page';
import ItemsContainer from 'elements/emby-itemscontainer/ItemsContainer';
import { useGetItems } from 'hooks/useFetchItems';
import globalize from 'lib/globalize';
import { getTmdbSagaId, orderPrismeMovies } from 'utils/prismeSagas';

export default function PrismeSagaPage() {
    const [params] = useSearchParams();
    const parentId = params.get('parentId') || undefined;
    const sagaId = params.get('saga') || '';
    const isValidSaga = !!parentId && /^[1-9]\d*$/.test(sagaId);
    const { data, isPending, isError } = useGetItems({
        parentId,
        recursive: true,
        includeItemTypes: [BaseItemKind.Movie],
        collapseBoxSetItems: false,
        fields: [ItemFields.ProviderIds, ItemFields.SortName, ItemFields.PrimaryImageAspectRatio],
        enableImageTypes: [ImageType.Primary, ImageType.Backdrop],
        enableTotalRecordCount: false
    }, isValidSaga);

    const films = orderPrismeMovies((data?.Items ?? []).filter(item => getTmdbSagaId(item) === sagaId));
    const collectionTitle = films[0]?.Name || globalize.translate('LabelCollection');
    let content;
    if (!isValidSaga) {
        content = <NoItemsMessage message='MessageNoCollectionsAvailable' />;
    } else if (isPending) {
        content = <Loading />;
    } else if (isError) {
        content = <p role='alert'>{globalize.translate('UnknownError')}</p>;
    } else if (!films.length) {
        content = <NoItemsMessage message='MessageNoItemsAvailable' />;
    } else {
        content = <>
            <h1 className='padded-left padded-right'>{collectionTitle}</h1>
            <ItemsContainer className='padded-left padded-right vertical-wrap' parentId={parentId}>
                <Cards items={films} cardOptions={{ shape: CardShape.Portrait, showTitle: true, showYear: true, overlayPlayButton: true }} />
            </ItemsContainer>
        </>;
    }

    return (
        <Page
            id='prismeSagaPage'
            title={collectionTitle}
            className='mainAnimatedPage libraryPage noSecondaryNavPage padded-bottom-page'
        >
            {content}
        </Page>
    );
}
