import { ImageType } from '@jellyfin/sdk/lib/generated-client/models/image-type';
import { ItemSortBy } from '@jellyfin/sdk/lib/generated-client/models/item-sort-by';
import Box from '@mui/material/Box';
import classNames from 'classnames';
import React, { type FC, SetStateAction, useCallback, useEffect, useMemo, useRef, useState } from 'react';

import { useLibrary } from 'apps/modern/features/libraries/hooks/useLibrary';
import { getDefaultLibraryViewSettings } from 'apps/modern/features/libraries/utils/settings';
import Cards from 'components/cardbuilder/Card/Cards';
import Card from 'components/cardbuilder/Card/Card';
import { setCardData } from 'components/cardbuilder/cardBuilder';
import { CardShape } from 'components/cardbuilder/utils/shape';
import NoItemsMessage from 'components/common/NoItemsMessage';
import Lists from 'components/listview/List/Lists';
import List from 'components/listview/List/List';
import Loading from 'components/loading/LoadingComponent';
import { ItemAction } from 'constants/itemAction';
import ItemsContainer from 'elements/emby-itemscontainer/ItemsContainer';
import { useApi } from 'hooks/useApi';
import globalize from 'lib/globalize';
import type { CardOptions } from 'types/cardOptions';
import { type LibraryViewSettings, ViewMode } from 'types/library';
import { LibraryTab } from 'types/libraryTab';
import type { ListOptions } from 'types/listOptions';
import type { ItemDto } from 'types/base/models/item-dto';
import { groupPrismeMovies } from 'utils/prismeSagas';

import AlphabetPicker from './AlphabetPicker';
import PrismeSagaCard from './PrismeSagaCard';
import useMediaQuery from '@mui/material/useMediaQuery';

const DISPLAY_BATCH = 100;

const ItemsView: FC = () => {
    const {
        id: parentId,
        collectionType,
        content,
        itemsResult,
        viewSettings,
        setViewSettings
    } = useLibrary();
    const viewType = content?.viewType ?? LibraryTab.Movies;
    const libraryViewSettings = viewSettings ?? getDefaultLibraryViewSettings(viewType);
    const setLibraryViewSettings = useMemo(
        // eslint-disable-next-line @typescript-eslint/no-unused-vars
        () => setViewSettings ?? ((action: SetStateAction<LibraryViewSettings>) => { /* no-op */ }),
        [setViewSettings]
    );
    const { isAlphabetPickerEnabled, noItemsMessage } = content ?? {};
    // Check if the alphabet picker will fit in the current viewport
    const isAlphabetPickerSupported = useMediaQuery(t => [
        // Extra small screens have no padding around letters but larger AppBar
        `${t.breakpoints.down('sm')} and (min-height: 575px)`,
        // Small screens have padding around letters but smaller AppBar
        // NOTE: Helper methods down/up add "@media" to the query string so use the value directly
        `(min-width: ${t.breakpoints.values.sm}px) and (min-height: 610px)`
    ].join(', '));

    const { __legacyApiClient__, user } = useApi();
    const items = itemsResult?.data?.Items;
    const useList = libraryViewSettings.ViewMode === ViewMode.ListView;
    const entries = useMemo(() => viewType === LibraryTab.Movies && parentId ?
        groupPrismeMovies(items ?? []) :
        (items ?? []), [items, parentId, viewType]);
    const viewKey = JSON.stringify([user?.Id, parentId, viewType, libraryViewSettings]);
    const [displayWindow, setDisplayWindow] = useState({ key: '', limit: DISPLAY_BATCH });
    const limit = displayWindow.key === viewKey ? displayWindow.limit : DISPLAY_BATCH;
    const visibleEntries = useMemo(() => entries.slice(0, limit), [entries, limit]);
    const visibleItems = useMemo(() => visibleEntries.filter((entry): entry is ItemDto => !('sagaId' in entry)), [visibleEntries]);
    const localMore = entries.length > limit;
    const hasMore = localMore || itemsResult?.hasNextPage;
    const { fetchNextPage, isFetchingNextPage, isFetchNextPageError, isFetching } = itemsResult ?? {};
    const loadMore = useCallback(() => {
        if (localMore) {
            setDisplayWindow({ key: viewKey, limit: limit + DISPLAY_BATCH });
        } else if (!isFetching && fetchNextPage) {
            setDisplayWindow({ key: viewKey, limit: Math.max(limit + DISPLAY_BATCH, entries.length + DISPLAY_BATCH) });
            void fetchNextPage({ cancelRefetch: false });
        }
    }, [entries.length, fetchNextPage, isFetching, limit, localMore, viewKey]);
    const moreButton = useRef<HTMLButtonElement>(null);
    useEffect(() => {
        if (!moreButton.current || isFetching || isFetchNextPageError || typeof IntersectionObserver === 'undefined') return;
        const observer = new IntersectionObserver(records => {
            if (records.some(record => record.isIntersecting)) loadMore();
        }, { rootMargin: '240px' });
        observer.observe(moreButton.current);
        return () => observer.disconnect();
    }, [hasMore, isFetching, isFetchNextPageError, loadMore]);

    // The query key for all items for the current user.
    // This should be used to invalidate queries that affect multiple parents, such as collections and playlists.
    const allItemsQueryKey = useMemo(() => ['User', user?.Id, 'Items'], [user?.Id]);
    // The query key for all views for the current parent item.
    const allViewsQueryKey = useMemo(() => [...allItemsQueryKey, parentId, 'ViewByType'], [allItemsQueryKey, parentId]);

    const getListOptions = useCallback(() => {
        const listOptions: ListOptions = {
            items: visibleItems,
            context: collectionType
        };

        if (viewType === LibraryTab.Songs) {
            listOptions.showParentTitle = true;
            listOptions.action = ItemAction.PlayAllFromHere;
            listOptions.smallIcon = true;
            listOptions.showArtist = true;
            listOptions.addToListButton = true;
        } else if (viewType === LibraryTab.Albums) {
            listOptions.sortBy = libraryViewSettings.SortBy[0];
            listOptions.addToListButton = true;
        } else if (viewType === LibraryTab.Episodes) {
            listOptions.showParentTitle = true;
        }

        return listOptions;
    }, [visibleItems, collectionType, viewType, libraryViewSettings.SortBy]);

    const getCardOptions = useCallback(() => {
        let shape;
        let preferThumb;
        let preferDisc;
        let preferLogo;

        if (libraryViewSettings.ImageType === ImageType.Banner) {
            shape = CardShape.Banner;
        } else if (libraryViewSettings.ImageType === ImageType.Disc) {
            shape = CardShape.Square;
            preferDisc = true;
        } else if (libraryViewSettings.ImageType === ImageType.Logo) {
            shape = CardShape.Backdrop;
            preferLogo = true;
        } else if (libraryViewSettings.ImageType === ImageType.Thumb) {
            shape = CardShape.Backdrop;
            preferThumb = true;
        } else {
            shape = CardShape.Auto;
        }

        const cardOptions: CardOptions = {
            shape,
            showTitle: libraryViewSettings.ShowTitle,
            showYear: libraryViewSettings.ShowYear,
            cardLayout: libraryViewSettings.CardLayout,
            centerText: true,
            context: collectionType,
            coverImage: preferLogo ? undefined : true,
            preferThumb,
            preferDisc,
            preferLogo,
            overlayText: !libraryViewSettings.ShowTitle,
            imageType: libraryViewSettings.ImageType,
            queryKey: allViewsQueryKey,
            serverId: __legacyApiClient__?.serverId()
        };

        if (
            viewType === LibraryTab.Songs
            || viewType === LibraryTab.Albums
            || viewType === LibraryTab.Episodes
        ) {
            cardOptions.showParentTitle = libraryViewSettings.ShowTitle;
            cardOptions.overlayPlayButton = true;
        } else if (viewType === LibraryTab.Artists || viewType === LibraryTab.Authors) {
            cardOptions.lines = 1;
            cardOptions.showYear = false;
            cardOptions.overlayPlayButton = true;
        } else if (viewType === LibraryTab.Channels) {
            cardOptions.shape = CardShape.Square;
            cardOptions.showDetailsMenu = true;
            cardOptions.showCurrentProgram = true;
            cardOptions.showCurrentProgramTime = true;
        } else if (viewType === LibraryTab.SeriesTimers) {
            cardOptions.shape = CardShape.Backdrop;
            cardOptions.showSeriesTimerTime = true;
            cardOptions.showSeriesTimerChannel = true;
            cardOptions.overlayMoreButton = true;
            cardOptions.lines = 3;
        } else if (viewType === LibraryTab.Movies) {
            cardOptions.overlayPlayButton = true;
        } else if (viewType === LibraryTab.Series || viewType === LibraryTab.Studios) {
            cardOptions.overlayMoreButton = true;
        }

        return cardOptions;
    }, [
        __legacyApiClient__,
        libraryViewSettings.ShowTitle,
        libraryViewSettings.ImageType,
        libraryViewSettings.ShowYear,
        libraryViewSettings.CardLayout,
        collectionType,
        allViewsQueryKey,
        viewType
    ]);

    const getItems = useCallback((): React.ReactElement => {
        if (!visibleEntries.length) {
            return <NoItemsMessage message={noItemsMessage ?? 'MessageNoItemsAvailable'} />;
        }

        if (parentId && visibleEntries.some(entry => 'sagaId' in entry)) {
            const cardOptions = getCardOptions();
            const listOptions = getListOptions();
            setCardData(visibleItems, cardOptions);
            return <>{visibleEntries.map((entry, index) => {
                if ('sagaId' in entry) {
                    return <PrismeSagaCard key={`saga-${entry.sagaId}`} saga={entry} parentId={parentId} list={useList} />;
                }
                const key = entry.Id ?? index;
                return useList ?
                    <List key={key} index={index} item={entry} listOptions={listOptions} /> :
                    <Card key={key} item={entry} cardOptions={cardOptions} />;
            })}</>;
        }

        if (useList) {
            return (
                <Lists
                    items={visibleItems}
                    listOptions={getListOptions()}
                />
            );
        }
        return (
            <Cards
                items={visibleItems}
                cardOptions={getCardOptions()}
            />
        );
    }, [
        useList,
        parentId,
        visibleEntries,
        visibleItems,
        getListOptions,
        getCardOptions,
        noItemsMessage
    ]);

    const handleAlphabetChange = useCallback((newValue: string | null | undefined) => {
        setLibraryViewSettings((prevState) => ({
            ...prevState,
            StartIndex: 0,
            Alphabet: newValue
        }));
    }, [setLibraryViewSettings]);

    const hasSortName = !libraryViewSettings.SortBy.includes(ItemSortBy.Random);

    const itemsContainerClass = classNames(
        'padded-left padded-right',
        libraryViewSettings.ViewMode === ViewMode.ListView ?
            'vertical-list' :
            'vertical-wrap'
    );

    return (
        <Box className='padded-bottom-page'>
            {isAlphabetPickerSupported && isAlphabetPickerEnabled && hasSortName && (
                <AlphabetPicker
                    value={libraryViewSettings.Alphabet}
                    onChange={handleAlphabetChange}
                />
            )}

            {(!itemsResult || itemsResult.isPending) ? (
                <Loading />
            ) : (
                <ItemsContainer
                    className={itemsContainerClass}
                    parentId={parentId}
                    reloadItems={itemsResult?.refetch}
                    queryKey={allItemsQueryKey}
                >
                    {getItems()}
                </ItemsContainer>
            )}
            {hasMore && (
                <div className='prismeLibraryMore'>
                    <button ref={moreButton} type='button' className='raised emby-button' onClick={loadMore} aria-busy={isFetchingNextPage} disabled={isFetchingNextPage}>
                        {globalize.translate(isFetchingNextPage ? 'FetchingData' : 'ShowMore')}
                    </button>
                </div>
            )}
        </Box>
    );
};

export default ItemsView;
