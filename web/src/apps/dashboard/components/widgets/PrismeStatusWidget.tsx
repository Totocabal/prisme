import type { TaskInfo } from '@jellyfin/sdk/lib/generated-client/models/task-info';
import { TaskState } from '@jellyfin/sdk/lib/generated-client/models/task-state';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import LinearProgress from '@mui/material/LinearProgress';
import Link from '@mui/material/Link';
import Paper from '@mui/material/Paper';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import { formatDistanceToNow } from 'date-fns';
import React, { type FC, type PropsWithChildren, useCallback, useMemo } from 'react';
import { Link as RouterLink } from 'react-router-dom';

import { usePrismeServices } from 'apps/dashboard/features/prisme/api';
import { lowestFreeSpace, nowPlaying } from 'apps/dashboard/features/prisme/status';
import { useReviewEntries } from 'apps/dashboard/features/prisme/useReviewEntries';
import useLiveSessions from 'apps/dashboard/features/sessions/hooks/useLiveSessions';
import { useSystemStorage } from 'apps/dashboard/features/storage/api/useSystemStorage';
import { useStartTask } from 'apps/dashboard/features/tasks/api/useStartTask';
import globalize from 'lib/globalize';
import { getLocaleWithSuffix } from 'utils/dateFnsLocale';
import { getReadableSize } from 'utils/file';

/** Tâche du plugin Prisme Métadonnées qui complète les fiches de toute la médiathèque. */
const ENRICH_TASK_KEY = 'PrismeMetadataEnrich';

/** Au-delà, on signale que le disque se remplit. */
const LOW_SPACE_RATIO = 0.1;

const StatusCard: FC<PropsWithChildren<{ title: string, href?: string }>> = ({ title, href, children }) => (
    <Paper className='prismeStatusCard' sx={{ p: 2.5 }}>
        <Stack spacing={1.25} sx={{ height: '100%' }}>
            {href ? (
                <Link component={RouterLink} to={href} underline='hover' color='inherit'>
                    <Typography variant='h3' component='h2'>{title} ›</Typography>
                </Link>
            ) : (
                <Typography variant='h3' component='h2'>{title}</Typography>
            )}
            {children}
        </Stack>
    </Paper>
);

const lastRun = (task?: TaskInfo) => {
    const end = task?.LastExecutionResult?.EndTimeUtc;
    return end ? formatDistanceToNow(Date.parse(end), getLocaleWithSuffix()) : undefined;
};

/** Ce qui répond à « est-ce que tout va bien ? », en haut de l'administration. */
const PrismeStatusWidget: FC<{ tasks?: TaskInfo[], onScanLibraries: () => void }> = ({ tasks, onScanLibraries }) => {
    const { data: services } = usePrismeServices();
    const { entries, isPending: isReviewPending } = useReviewEntries();
    const { data: sessions } = useLiveSessions();
    const { data: storage } = useSystemStorage();
    const startTask = useStartTask();

    const scanTask = tasks?.find(task => task.Key === 'RefreshLibrary');
    const enrichTask = tasks?.find(task => task.Key === ENRICH_TASK_KEY);
    const playing = useMemo(() => nowPlaying(sessions), [ sessions ]);
    const disk = useMemo(() => lowestFreeSpace(storage), [ storage ]);

    const onEnrich = useCallback(() => {
        if (enrichTask?.Id) startTask.mutate({ taskId: enrichTask.Id });
    }, [ enrichTask, startTask ]);

    const renderTask = (task: TaskInfo | undefined, label: string) => {
        if (task && task.State !== TaskState.Idle) {
            return (
                <Stack spacing={0.5}>
                    <Typography>{globalize.translate('PrismeStatusRunning', label)}</Typography>
                    <LinearProgress
                        variant={task.CurrentProgressPercentage ? 'determinate' : 'indeterminate'}
                        value={task.CurrentProgressPercentage ?? 0}
                    />
                </Stack>
            );
        }
        const when = lastRun(task);
        return (
            <Typography color='text.secondary'>
                {when ? globalize.translate('PrismeStatusLastRun', label, when) : globalize.translate('PrismeStatusNeverRun', label)}
            </Typography>
        );
    };

    const lowSpace = disk && disk.total > 0 && disk.free / disk.total < LOW_SPACE_RATIO;
    const keys: [string, boolean | undefined][] = [
        [ 'TMDb', services?.Tmdb.Configured ],
        [ 'Gemini', services?.Gemini.Configured ],
        [ 'OMDb', services?.Omdb.Configured ]
    ];

    return (
        <div className='prismeStatusGrid'>
            <StatusCard title={globalize.translate('PrismeAdminLibrary')} href='/dashboard/libraries'>
                {renderTask(scanTask, globalize.translate('PrismeStatusScan'))}
                {enrichTask && renderTask(enrichTask, globalize.translate('PrismeStatusEnrich'))}
                <Stack direction='row' spacing={1} flexWrap='wrap' useFlexGap sx={{ mt: 'auto' }}>
                    <Button
                        size='small'
                        onClick={onScanLibraries}
                        disabled={!scanTask || scanTask.State !== TaskState.Idle}
                    >
                        {globalize.translate('PrismeStatusScanAction')}
                    </Button>
                    {enrichTask && (
                        <Button
                            size='small'
                            variant='outlined'
                            onClick={onEnrich}
                            disabled={enrichTask.State !== TaskState.Idle || startTask.isPending}
                        >
                            {globalize.translate('PrismeStatusEnrichAction')}
                        </Button>
                    )}
                </Stack>
            </StatusCard>

            <StatusCard title={globalize.translate('PrismeStatusPlaying')} href='/dashboard/devices'>
                {playing.length === 0 ? (
                    <Typography color='text.secondary'>{globalize.translate('PrismeStatusNothingPlaying')}</Typography>
                ) : playing.map(play => (
                    <Typography key={play.id} noWrap>
                        <strong>{play.device}</strong>
                        {` · ${play.title}`}
                        {play.paused ? ` (${globalize.translate('PrismeStatusPaused')})` : ''}
                    </Typography>
                ))}
            </StatusCard>

            <StatusCard title={globalize.translate('PrismeAdminReview')} href='/dashboard/prisme/review'>
                <Typography variant='h2' component='p'>
                    {isReviewPending ? '…' : entries.length}
                </Typography>
                <Typography color='text.secondary'>
                    {globalize.translate(entries.length ? 'PrismeStatusReviewSome' : 'PrismeStatusReviewNone')}
                </Typography>
            </StatusCard>

            <StatusCard title={globalize.translate('PrismeAdminServices')} href='/dashboard/prisme'>
                {services ? (
                    <Stack direction='row' spacing={1} flexWrap='wrap' useFlexGap>
                        {keys.map(([ name, configured ]) => (
                            <Chip
                                key={name}
                                size='small'
                                color={configured ? 'success' : 'default'}
                                variant={configured ? 'filled' : 'outlined'}
                                label={`${name} · ${globalize.translate(configured ? 'PrismeAdminKeyConfigured' : 'PrismeAdminKeyMissing')}`}
                            />
                        ))}
                    </Stack>
                ) : (
                    <Typography color='text.secondary'>{globalize.translate('PrismeAdminPluginMissing')}</Typography>
                )}
                {services && !services.RecommendationsEnabled && (
                    <Typography color='text.secondary'>{globalize.translate('PrismeStatusRecommendationsOff')}</Typography>
                )}
            </StatusCard>

            <StatusCard title={globalize.translate('PrismeStatusDisk')} href='/dashboard/settings'>
                {disk ? (
                    <>
                        <Typography color={lowSpace ? 'error' : undefined}>
                            {globalize.translate('PrismeStatusFree', getReadableSize(disk.free), getReadableSize(disk.total))}
                        </Typography>
                        <LinearProgress
                            variant='determinate'
                            color={lowSpace ? 'error' : 'primary'}
                            value={disk.total > 0 ? 100 - (disk.free / disk.total) * 100 : 0}
                        />
                        <Typography color='text.secondary' variant='body2'>
                            {disk.library ?
                                globalize.translate('PrismeStatusDiskLibrary', disk.library) :
                                globalize.translate('PrismeStatusDiskServer')}
                        </Typography>
                    </>
                ) : (
                    <Typography color='text.secondary'>…</Typography>
                )}
            </StatusCard>
        </div>
    );
};

export default PrismeStatusWidget;
