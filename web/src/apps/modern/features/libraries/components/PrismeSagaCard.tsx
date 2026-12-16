import React from 'react';
import { Link } from 'react-router-dom';

import { getCardImageUrl } from 'components/cardbuilder/utils/url';
import { CardShape } from 'components/cardbuilder/utils/shape';
import { useApi } from 'hooks/useApi';
import globalize from 'lib/globalize';
import type { PrismeSaga } from 'utils/prismeSagas';

export default function PrismeSagaCard({ saga, parentId, list }: Readonly<{ saga: PrismeSaga; parentId: string; list: boolean }>) {
    const { api } = useApi();
    const { imgUrl } = getCardImageUrl({ api, item: saga.cover, options: { width: 300 }, shape: CardShape.Portrait });
    const query = new URLSearchParams({ parentId, saga: saga.sagaId });
    const title = saga.cover.Name || globalize.translate('Collections');
    const collection = globalize.translate('LabelCollection');
    const label = `${collection} · ${title}`;

    if (list) {
        return <Link className='listItem prismeSagaListItem' to={`/prisme-saga?${query}`} aria-label={label}>{title}</Link>;
    }

    return (
        <Link className='card portraitCard prismeSagaCard' to={`/prisme-saga?${query}`} aria-label={label}>
            <div className='cardBox cardBox-bottompadded'>
                <div className='cardScalable'>
                    <div className='cardPadder cardPadder-portrait' />
                    {imgUrl && <img className='prismeSagaArtwork' src={imgUrl} alt='' loading='lazy' />}
                    <span className='prismeSagaLabel'>{collection}</span>
                </div>
                <div className='cardText'>{title}</div>
            </div>
        </Link>
    );
}
