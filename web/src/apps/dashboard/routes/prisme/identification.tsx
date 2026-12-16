import { TaskState } from '@jellyfin/sdk/lib/generated-client/models/task-state';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import Link from '@mui/material/Link';
import Paper from '@mui/material/Paper';
import Stack from '@mui/material/Stack';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import PrismeIcon from 'components/prisme/PrismeIcon';
import React, { type FC, type FormEvent, useCallback, useState } from 'react';

import {
    type DoubtfulTitle,
    type IdentificationProposal,
    IDENTIFY_TASK_KEY,
    formatRuntime,
    scoreColor,
    useApplyIdentification,
    useDismissIdentification,
    useIdentification,
    useSearchProposals
} from 'apps/dashboard/features/prisme/identification';
import { useStartTask } from 'apps/dashboard/features/tasks/api/useStartTask';
import { useTasks } from 'apps/dashboard/features/tasks/api/useTasks';
import Loading from 'components/loading/LoadingComponent';
import Page from 'components/Page';
import globalize from 'lib/globalize';

/** Une proposition : affiche, titre, année, durée, note et ce qui la justifie. */
const ProposalCard: FC<{ proposal: IdentificationProposal, current: boolean, busy: boolean, onChoose: () => void }> = ({
    proposal, current, busy, onChoose
}) => {
    const details = [
        proposal.Year,
        proposal.Kind === 'tv' && proposal.RuntimeMinutes ?
            globalize.translate('PrismeIdentifyEpisodeRuntime', formatRuntime(proposal.RuntimeMinutes)) :
            formatRuntime(proposal.RuntimeMinutes)
    ].filter(Boolean).join(' · ');

    return (
        <Paper variant='outlined' className='prismeIdentifyProposal'>
            <Box className='prismeReviewThumb prismeIdentifyPoster'>
                {proposal.PosterUrl ? <img src={proposal.PosterUrl} alt='' loading='lazy' /> : <PrismeIcon name='image-missing' />}
            </Box>
            <Stack spacing={0.5} sx={{ minWidth: 0, flex: 1 }}>
                <Link
                    href={`https://www.themoviedb.org/${proposal.Kind}/${proposal.TmdbId}`}
                    target='_blank'
                    rel='noopener noreferrer'
                    underline='hover'
                    fontWeight={600}
                >
                    {proposal.Name}
                </Link>
                {proposal.OriginalName && proposal.OriginalName !== proposal.Name && (
                    <Typography variant='body2' color='text.secondary' noWrap>{proposal.OriginalName}</Typography>
                )}
                {details && <Typography variant='body2' color='text.secondary'>{details}</Typography>}
                <Typography variant='body2' color='text.secondary'>{proposal.Reason}</Typography>
                <Stack direction='row' spacing={1} alignItems='center' sx={{ pt: 0.5 }}>
                    <Chip size='small' color={scoreColor(proposal.Score)} label={`${proposal.Score} %`} />
                    {current ? (
                        <Chip size='small' variant='outlined' label={globalize.translate('PrismeIdentifyCurrent')} />
                    ) : (
                        <Button size='small' variant='contained' disabled={busy} onClick={onChoose}>
                            {globalize.translate('PrismeIdentifyChoose')}
                        </Button>
                    )}
                </Stack>
            </Stack>
        </Paper>
    );
};

/** Un titre douteux : ce que dit le fichier, puis les propositions à départager. */
const DoubtfulRow: FC<{ entry: DoubtfulTitle }> = ({ entry }) => {
    const apply = useApplyIdentification();
    const dismiss = useDismissIdentification();
    const search = useSearchProposals();
    const [ query, setQuery ] = useState('');
    const proposals = search.data ?? entry.Proposals;
    const busy = apply.isPending || dismiss.isPending;

    const onSearch = useCallback((e: FormEvent) => {
        e.preventDefault();
        if (query.trim()) search.mutate({ itemId: entry.ItemId, query: query.trim() });
    }, [ entry.ItemId, query, search ]);

    const onQuery = useCallback((e: React.ChangeEvent<HTMLInputElement>) => setQuery(e.target.value), []);
    const onDismiss = useCallback(() => dismiss.mutate(entry.ItemId), [ dismiss, entry.ItemId ]);

    const facts = [
        entry.Year,
        entry.Kind === 'tv' && entry.EpisodeCount ?
            globalize.translate('PrismeIdentifyEpisodes', entry.EpisodeCount, formatRuntime(entry.RuntimeMinutes) ?? '?') :
            formatRuntime(entry.RuntimeMinutes)
    ].filter(Boolean).join(' · ');

    return (
        <Paper sx={{ p: 2 }}>
            <Stack spacing={1.5}>
                <Stack direction='row' spacing={2} alignItems='flex-start' justifyContent='space-between' flexWrap='wrap' useFlexGap>
                    <Stack spacing={0.5} sx={{ minWidth: 0 }}>
                        <Link href={`#/details?id=${entry.ItemId}`} underline='hover' variant='h6'>
                            {entry.Name}
                        </Link>
                        <Typography variant='body2' className='prismeIdentifyFile'>{entry.FileName}</Typography>
                        <Typography variant='body2' color='text.secondary'>
                            {[ globalize.translate(entry.Kind === 'tv' ? 'PrismeKindSeries' : 'PrismeKindMovie'), facts ].filter(Boolean).join(' · ')}
                        </Typography>
                        <Typography variant='body2' color='warning.main'>{entry.Reason}</Typography>
                    </Stack>
                    <Button variant='outlined' disabled={busy} onClick={onDismiss}>
                        {globalize.translate(entry.CurrentTmdbId ? 'PrismeIdentifyKeep' : 'PrismeIdentifyIgnore')}
                    </Button>
                </Stack>

                {proposals.length === 0 ? (
                    <Alert severity='info'>{globalize.translate('PrismeIdentifyNoProposal')}</Alert>
                ) : (
                    <Box className='prismeIdentifyGrid'>
                        {proposals.map(proposal => (
                            <ProposalCard
                                key={proposal.TmdbId}
                                proposal={proposal}
                                current={proposal.TmdbId === entry.CurrentTmdbId}
                                busy={busy}
                                // eslint-disable-next-line react/jsx-no-bind
                                onChoose={() => apply.mutate({ itemId: entry.ItemId, tmdbId: proposal.TmdbId })}
                            />
                        ))}
                    </Box>
                )}

                <Stack component='form' direction='row' spacing={1} onSubmit={onSearch}>
                    <TextField
                        size='small'
                        value={query}
                        onChange={onQuery}
                        placeholder={globalize.translate('PrismeIdentifySearchPlaceholder')}
                        sx={{ flex: 1, maxWidth: '28rem' }}
                    />
                    <Button type='submit' disabled={search.isPending || !query.trim()}>
                        {globalize.translate(search.isPending ? 'PrismeReviewSearching' : 'PrismeReviewSearch')}
                    </Button>
                </Stack>
                {apply.isError && <Alert severity='error'>{globalize.translate('PrismeIdentifyApplyError')}</Alert>}
            </Stack>
        </Paper>
    );
};

export const Component = () => {
    const { data, isPending, isError } = useIdentification();
    const { data: tasks } = useTasks({ isHidden: false });
    const startTask = useStartTask();
    const task = tasks?.find(t => t.Key === IDENTIFY_TASK_KEY);

    const onCheckAll = useCallback(() => {
        if (task?.Id) startTask.mutate({ taskId: task.Id });
    }, [ startTask, task ]);

    if (isPending) {
        return <Loading />;
    }

    let content;
    if (isError || !data) {
        content = <Alert severity='error'>{globalize.translate('PrismeIdentifyLoadError')}</Alert>;
    } else if (!data.Available) {
        content = <Alert severity='warning'>{globalize.translate('PrismeIdentifyNoKey')}</Alert>;
    } else if (data.Items.length === 0) {
        content = <Alert severity='success'>{globalize.translate('PrismeIdentifyNothing')}</Alert>;
    } else {
        content = (
            <Stack spacing={2}>
                {data.Items.map(entry => <DoubtfulRow key={entry.ItemId} entry={entry} />)}
            </Stack>
        );
    }

    return (
        <Page
            id='prismeIdentificationPage'
            title={globalize.translate('PrismeAdminIdentification')}
            className='mainAnimatedPage type-interior'
        >
            <Box className='content-primary'>
                <Stack spacing={3}>
                    <Typography variant='h1'>{globalize.translate('PrismeAdminIdentification')}</Typography>
                    <Typography>{globalize.translate('PrismeIdentifyHelp')}</Typography>
                    {data && !data.Enabled && <Alert severity='info'>{globalize.translate('PrismeIdentifyDisabled')}</Alert>}
                    {task && data?.Available && (
                        <div>
                            <Button
                                variant='outlined'
                                onClick={onCheckAll}
                                disabled={task.State !== TaskState.Idle || startTask.isPending}
                            >
                                {globalize.translate(task.State === TaskState.Idle ? 'PrismeIdentifyCheckAll' : 'PrismeIdentifyChecking')}
                            </Button>
                        </div>
                    )}
                    {content}
                </Stack>
            </Box>
        </Page>
    );
};

Component.displayName = 'PrismeIdentificationPage';
