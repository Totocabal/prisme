import type { BaseItemDto } from '@jellyfin/sdk/lib/generated-client';
import { CollectionType } from '@jellyfin/sdk/lib/generated-client/models/collection-type';
import React, { FC } from 'react';

import PrismeIcon, { type PrismeIconName } from 'components/prisme/PrismeIcon';
import { getLibraryIcon } from 'utils/image';
import { MetaView } from '../constants/metaView';

interface LibraryIconProps {
    item: BaseItemDto
}

const BY_TYPE: Partial<Record<CollectionType, PrismeIconName>> = {
    [CollectionType.Movies]: 'films',
    [CollectionType.Tvshows]: 'shows',
    [CollectionType.Music]: 'music',
    [CollectionType.Homevideos]: 'photos',
    [CollectionType.Photos]: 'photos',
    [CollectionType.Livetv]: 'live-tv',
    [CollectionType.Trailers]: 'trailers',
    [CollectionType.Musicvideos]: 'music-videos',
    [CollectionType.Books]: 'books',
    [CollectionType.Boxsets]: 'sagas',
    [CollectionType.Playlists]: 'playlists'
};

const iconFor = (item: BaseItemDto): PrismeIconName => {
    if (item.Id === MetaView.Favorites.Id) return 'favorites';
    // getLibraryIcon reconnaît aussi les rubriques jeunesse d'après leur nom.
    const legacy = getLibraryIcon(item.CollectionType, item.Name);
    if (legacy === 'star_outline') return 'youth';
    if (legacy === 'movie') return 'films';
    if (legacy === 'tv') return 'shows';
    if (!item.CollectionType) return 'mixed';
    return BY_TYPE[item.CollectionType] ?? 'folder';
};

const LibraryIcon: FC<LibraryIconProps> = ({ item }) => <PrismeIcon name={iconFor(item)} />;

export default LibraryIcon;
