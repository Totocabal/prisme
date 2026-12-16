import { ImageType } from '@jellyfin/sdk/lib/generated-client/models/image-type';
import { MetadataRefreshMode } from '@jellyfin/sdk/lib/generated-client/models/metadata-refresh-mode';
import { getImageApi } from '@jellyfin/sdk/lib/utils/api/image-api';
import { getLibraryApi } from '@jellyfin/sdk/lib/utils/api/library-api';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import Link from '@mui/material/Link';
import Paper from '@mui/material/Paper';
import Stack from '@mui/material/Stack';
import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import Typography from '@mui/material/Typography';
import PrismeIcon from 'components/prisme/PrismeIcon';
import React, { type FC, type SyntheticEvent, useCallback, useMemo, useState } from 'react';

import {
    REVIEW_ISSUES,
    type ReviewEntry,
    type ReviewIssue,
    countByIssue
} from 'apps/dashboard/features/prisme/review';
import { REVIEW_QUERY_KEY, useReviewEntries } from 'apps/dashboard/features/prisme/useReviewEntries';
import imageeditor from 'components/imageeditor/imageeditor';
import Loading from 'components/loading/LoadingComponent';
import Page from 'components/Page';
import { useApi } from 'hooks/useApi';
import globalize from 'lib/globalize';
import { ServerConnections } from 'lib/jellyfin-apiclient';
import { queryClient } from 'utils/query/queryClient';

const PAGE_SIZE = 60;

const ISSUE_LABEL: Record<ReviewIssue, string> = {
    logo: 'PrismeReviewNoLogo',
    poster: 'PrismeReviewNoPoster',
    backdrop: 'PrismeReviewNoBackdrop'
};

const ISSUE_HELP: Record<ReviewIssue, string> = {
    logo: 'PrismeReviewNoLogoHelp',
    poster: 'PrismeReviewNoPosterHelp',
    backdrop: 'PrismeReviewNoBackdropHelp'
};

const TYPE_LABEL: Record<string, string> = {
    Movie: 'PrismeKindMovie',
    Series: 'PrismeKindSeries',
    BoxSet: 'PrismeKindSaga'
};

const invalidate = () => queryClient.invalidateQueries({ queryKey: [ REVIEW_QUERY_KEY ] });

const ReviewRow: FC<{ entry: ReviewEntry, issue: ReviewIssue }> = ({ entry, issue }) => {
    const { api } = useApi();
    const { item, issues } = entry;
    const [ searching, setSearching ] = useState(false);

    const poster = api && item.Id && item.ImageTags?.Primary ?
        getImageApi(api).getItemImageUrlById(item.Id, ImageType.Primary, { fillHeight: 120, quality: 90, tag: item.ImageTags.Primary }) :
        undefined;

    // L'éditeur d'images de Jellyfin, avec la recherche par titre de Prisme.
    const onEdit = useCallback(() => {
        imageeditor.show({
            itemId: item.Id,
            serverId: ServerConnections.currentApiClient()?.serverId()
        }).then(invalidate).catch(() => {
            /* fermé sans changement */
        });
    }, [ item.Id ]);

    // Demande au serveur les images manquantes, sans toucher à celles qui existent.
    const onSearch = useCallback(() => {
        if (!api || !item.Id) return;
        setSearching(true);
        getLibraryApi(api).refreshItem({
            itemId: item.Id,
            metadataRefreshMode: MetadataRefreshMode.Default,
            imageRefreshMode: MetadataRefreshMode.FullRefresh,
            replaceAllImages: false,
            replaceAllMetadata: false
        }).then(() => new Promise(resolve => setTimeout(resolve, 4000)))
            .then(invalidate)
            .catch(() => {
                /* la ligne reste telle quelle */
            })
            .finally(() => setSearching(false));
    }, [ api, item.Id ]);

    return (
        <Paper className='prismeReviewRow' sx={{ p: 1.5 }}>
            <Stack direction='row' spacing={2} alignItems='center'>
                <Box className='prismeReviewThumb'>
                    {poster ? <img src={poster} alt='' loading='lazy' /> : <PrismeIcon name='image-missing' />}
                </Box>
                <Stack spacing={0.5} sx={{ flex: 1, minWidth: 0 }}>
                    <Link href={`#/details?id=${item.Id}&serverId=${item.ServerId}`} underline='hover' noWrap>
                        {item.Name}
                    </Link>
                    <Typography variant='body2' color='text.secondary'>
                        {[ globalize.translate(TYPE_LABEL[item.Type ?? ''] ?? 'Other'), item.ProductionYear ].filter(Boolean).join(' · ')}
                    </Typography>
                    <Stack direction='row' spacing={0.75} flexWrap='wrap' useFlexGap>
                        {issues.map(other => (
                            <Chip
                                key={other}
                                size='small'
                                variant={other === issue ? 'filled' : 'outlined'}
                                label={globalize.translate(ISSUE_LABEL[other])}
                            />
                        ))}
                    </Stack>
                </Stack>
                <Stack direction='row' spacing={1} sx={{ flex: 'none' }}>
                    <Button variant='outlined' onClick={onSearch} disabled={searching}>
                        {globalize.translate(searching ? 'PrismeReviewSearching' : 'PrismeReviewSearch')}
                    </Button>
                    <Button onClick={onEdit}>{globalize.translate('PrismeReviewEdit')}</Button>
                </Stack>
            </Stack>
        </Paper>
    );
};

export const Component = () => {
    const [ selected, setSelected ] = useState<ReviewIssue>();
    const [ shown, setShown ] = useState(PAGE_SIZE);

    const { entries, isPending, isError } = useReviewEntries();
    const counts = useMemo(() => countByIssue(entries), [ entries ]);
    const issue = selected ?? REVIEW_ISSUES.find(i => counts[i] > 0) ?? 'logo';
    const visible = useMemo(() => entries.filter(e => e.issues.includes(issue)), [ entries, issue ]);

    const onTab = useCallback((_e: SyntheticEvent, value: ReviewIssue) => {
        setSelected(value);
        setShown(PAGE_SIZE);
    }, []);

    const onMore = useCallback(() => setShown(count => count + PAGE_SIZE), []);

    if (isPending) {
        return <Loading />;
    }

    let content;
    if (isError) {
        content = <Alert severity='error'>{globalize.translate('PrismeReviewLoadError')}</Alert>;
    } else if (entries.length === 0) {
        content = <Alert severity='success'>{globalize.translate('PrismeReviewNothing')}</Alert>;
    } else {
        content = (
            <>
                <Tabs value={issue} onChange={onTab} variant='scrollable'>
                    {REVIEW_ISSUES.map(i => (
                        <Tab
                            key={i}
                            value={i}
                            label={`${globalize.translate(ISSUE_LABEL[i])} (${counts[i]})`}
                        />
                    ))}
                </Tabs>
                <Typography color='text.secondary'>{globalize.translate(ISSUE_HELP[issue])}</Typography>

                {visible.length === 0 ? (
                    <Alert severity='success'>{globalize.translate('PrismeReviewNothing')}</Alert>
                ) : (
                    <Stack spacing={1.5}>
                        {visible.slice(0, shown).map(entry => (
                            <ReviewRow key={entry.item.Id} entry={entry} issue={issue} />
                        ))}
                    </Stack>
                )}

                {visible.length > shown && (
                    <div>
                        <Button variant='outlined' onClick={onMore}>
                            {globalize.translate('PrismeReviewMore', visible.length - shown)}
                        </Button>
                    </div>
                )}
            </>
        );
    }

    return (
        <Page
            id='prismeReviewPage'
            title={globalize.translate('PrismeAdminReview')}
            className='mainAnimatedPage type-interior'
        >
            <Box className='content-primary'>
                <Stack spacing={3}>
                    <Typography variant='h1'>{globalize.translate('PrismeAdminReview')}</Typography>
                    <Typography>{globalize.translate('PrismeReviewHelp')}</Typography>

                    {content}
                </Stack>
            </Box>
        </Page>
    );
};

Component.displayName = 'PrismeReviewPage';
