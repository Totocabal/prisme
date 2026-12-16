import Box from '@mui/material/Box';
import Collapse from '@mui/material/Collapse';
import List from '@mui/material/List';
import ListItem from '@mui/material/ListItem';
import ListItemButton from '@mui/material/ListItemButton';
import ListItemIcon from '@mui/material/ListItemIcon';
import ListItemText from '@mui/material/ListItemText';
import ListSubheader from '@mui/material/ListSubheader';
import PrismeIcon from 'components/prisme/PrismeIcon';
import React, { type FC, type ReactNode, useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';

import { useConfigurationPages } from 'apps/dashboard/features/plugins/api/useConfigurationPages';
import ResponsiveDrawer, { ResponsiveDrawerProps } from 'components/ResponsiveDrawer';
import globalize from 'lib/globalize';
import Dashboard from 'utils/dashboard';

interface NavEntry {
    to: string
    label: string
    icon: ReactNode
    /** Pages rattachées à cette ligne en plus de ses sous-pages. */
    include?: string[]
}

interface NavGroup {
    id: string
    title?: string
    entries: NavEntry[]
    /** Groupe replié tant que la page ouverte n'en fait pas partie. */
    collapsible?: boolean
}

/** Score d'une adresse du menu pour la page affichée : -1 si elle ne correspond pas, plus haut si plus précise. */
const matchScore = (target: string, pathname: string, search: string) => {
    const [ path, query ] = target.split('?');
    if (query) {
        const current = new URLSearchParams(search);
        for (const [ key, value ] of new URLSearchParams(query)) {
            if (current.get(key) !== value) return -1;
        }
        return pathname === path ? target.length + 1000 : -1;
    }
    if (pathname === path) return path.length + 500;
    return pathname.startsWith(`${path}/`) ? path.length : -1;
};

const entryScore = (entry: NavEntry, pathname: string, search: string) => Math.max(
    ...[ entry.to, ...(entry.include ?? []) ].map(target => matchScore(target, pathname, search))
);

const PRISME_PLUGIN = /^prisme/i;

const GroupToggle: FC<{ id: string, title?: string, isOpen: boolean, onToggle: (id: string) => void }> = ({
    id, title, isOpen, onToggle
}) => {
    const onClick = useCallback(() => onToggle(id), [ id, onToggle ]);
    return (
        <ListItem disablePadding>
            <ListItemButton className='prismeNavToggle' aria-expanded={isOpen} onClick={onClick}>
                <ListItemText primary={title} />
                <PrismeIcon name='expand' className={isOpen ? 'prismeIconFlip' : undefined} />
            </ListItemButton>
        </ListItem>
    );
};

/** Menu de l'administration, rangé selon PRISME-ADMIN.md et dessiné comme la barre latérale de Prisme TV. */
const AppDrawer: FC<ResponsiveDrawerProps> = ({
    open = false,
    onClose,
    onOpen
}) => {
    const location = useLocation();
    const { data: pagesInfo } = useConfigurationPages();

    const groups = useMemo<NavGroup[]>(() => {
        const pluginPages = pagesInfo ?? [];
        const prismePages = pluginPages.filter(page => PRISME_PLUGIN.test(page.Name ?? ''));
        const otherMenuPages = pluginPages.filter(page => !PRISME_PLUGIN.test(page.Name ?? '') && page.EnableInMainMenu);

        return [
            {
                id: 'status',
                entries: [
                    { to: '/dashboard', label: globalize.translate('PrismeAdminStatus'), icon: <PrismeIcon name='server-status' /> }
                ]
            },
            {
                id: 'library',
                title: globalize.translate('PrismeAdminLibrary'),
                entries: [
                    { to: '/dashboard/libraries', label: globalize.translate('HeaderLibraries'), icon: <PrismeIcon name='libraries' /> },
                    { to: '/dashboard/prisme/review', label: globalize.translate('PrismeAdminReview'), icon: <PrismeIcon name='review' /> },
                    { to: '/dashboard/prisme/identification', label: globalize.translate('PrismeAdminIdentification'), icon: <PrismeIcon name='search' /> },
                    { to: '/metadata', label: globalize.translate('PrismeAdminMetadataEditor'), icon: <PrismeIcon name='metadata-editor' /> },
                    { to: '/dashboard/libraries/metadata', label: globalize.translate('PrismeAdminMetadataLanguage'), icon: <PrismeIcon name='metadata-language' /> },
                    { to: '/dashboard/libraries/display', label: globalize.translate('PrismeAdminPresentation'), icon: <PrismeIcon name='presentation' /> }
                ]
            },
            {
                id: 'prisme',
                title: 'Prisme',
                entries: [
                    { to: '/dashboard/prisme', label: globalize.translate('PrismeAdminServices'), icon: <PrismeIcon name='service-keys' /> },
                    { to: '/dashboard/prisme/categories', label: globalize.translate('PrismeAdminCategories'), icon: <PrismeIcon name='presentation' /> },
                    { to: '/dashboard/prisme/recommendations', label: globalize.translate('PrismeAdminRecommendations'), icon: <PrismeIcon name='recommendations' /> },
                    { to: '/dashboard/prisme/sagas', label: globalize.translate('PrismeAdminSagas'), icon: <PrismeIcon name='sagas-recent' /> },
                    // Le reste des réglages du plugin (complétion des fiches, épisodes) garde sa page.
                    ...prismePages.map(page => ({
                        to: `/${Dashboard.getPluginUrl(page.Name)}`,
                        label: globalize.translate('PrismeAdminAutoMetadata'),
                        icon: <PrismeIcon name='auto-metadata' />
                    }))
                ]
            },
            {
                id: 'playback',
                title: globalize.translate('TitlePlayback'),
                entries: [
                    { to: '/dashboard/playback/transcoding', label: globalize.translate('Transcoding'), icon: <PrismeIcon name='transcoding' /> },
                    { to: '/dashboard/playback/resume', label: globalize.translate('ButtonResume'), icon: <PrismeIcon name='resume' /> },
                    { to: '/dashboard/playback/streaming', label: globalize.translate('TabStreaming'), icon: <PrismeIcon name='streaming' /> },
                    { to: '/dashboard/playback/trickplay', label: globalize.translate('PrismeAdminPreviews'), icon: <PrismeIcon name='previews' /> },
                    { to: '/dashboard/devices', label: globalize.translate('HeaderDevices'), icon: <PrismeIcon name='devices' /> }
                ]
            },
            {
                id: 'users',
                entries: [
                    { to: '/dashboard/users', label: globalize.translate('HeaderUsers'), icon: <PrismeIcon name='users' /> }
                ]
            },
            {
                id: 'system',
                title: globalize.translate('PrismeAdminSystem'),
                entries: [
                    { to: '/dashboard/settings', label: globalize.translate('General'), icon: <PrismeIcon name='general' /> },
                    { to: '/dashboard/networking', label: globalize.translate('TabNetworking'), icon: <PrismeIcon name='network' /> },
                    { to: '/dashboard/tasks', label: globalize.translate('TabScheduledTasks'), icon: <PrismeIcon name='tasks' /> },
                    { to: '/dashboard/activity', label: globalize.translate('HeaderActivity'), icon: <PrismeIcon name='activity' /> },
                    { to: '/dashboard/logs', label: globalize.translate('TabLogs'), icon: <PrismeIcon name='logs' /> },
                    { to: '/dashboard/backups', label: globalize.translate('HeaderBackups'), icon: <PrismeIcon name='backups' /> }
                ]
            },
            {
                id: 'advanced',
                title: globalize.translate('TabAdvanced'),
                collapsible: true,
                entries: [
                    {
                        to: '/dashboard/plugins',
                        label: globalize.translate('TabPlugins'),
                        icon: <PrismeIcon name='plugins' />,
                        include: [ '/configurationpage' ]
                    },
                    ...otherMenuPages.map(page => ({
                        to: `/${Dashboard.getPluginUrl(page.Name)}`,
                        label: page.DisplayName ?? page.Name ?? '',
                        icon: <PrismeIcon name='plugin-page' />
                    })),
                    { to: '/dashboard/keys', label: globalize.translate('HeaderApiKeys'), icon: <PrismeIcon name='api-keys' /> },
                    { to: '/dashboard/branding', label: globalize.translate('PrismeAdminBranding'), icon: <PrismeIcon name='branding' /> },
                    { to: '/dashboard/libraries/nfo', label: globalize.translate('PrismeAdminKodi'), icon: <PrismeIcon name='kodi' /> },
                    { to: '/dashboard/livetv', label: globalize.translate('LiveTV'), icon: <PrismeIcon name='admin-live-tv' /> },
                    { to: '/dashboard/livetv/recordings', label: globalize.translate('HeaderDVR'), icon: <PrismeIcon name='dvr' /> }
                ]
            }
        ];
    }, [ pagesInfo ]);

    // Une seule ligne allumée : la plus précise pour la page affichée (sous-pages comprises).
    const selectedTo = useMemo(() => {
        let best: string | undefined;
        let bestScore = -1;
        for (const group of groups) {
            for (const entry of group.entries) {
                const score = entryScore(entry, location.pathname, location.search);
                if (score > bestScore) {
                    best = entry.to;
                    bestScore = score;
                }
            }
        }
        return best;
    }, [ groups, location.pathname, location.search ]);

    const selectedGroup = groups.find(group => group.entries.some(entry => entry.to === selectedTo))?.id;
    const [ openGroups, setOpenGroups ] = useState<ReadonlySet<string>>(new Set());

    // Le groupe replié s'ouvre de lui-même quand la page affichée en fait partie.
    useEffect(() => {
        if (selectedGroup) setOpenGroups(current => new Set(current).add(selectedGroup));
    }, [ selectedGroup ]);

    const toggleGroup = useCallback((id: string) => {
        setOpenGroups(current => {
            const next = new Set(current);
            if (next.has(id)) next.delete(id);
            else next.add(id);
            return next;
        });
    }, []);

    const renderEntry = (entry: NavEntry) => (
        <ListItem key={entry.to} disablePadding>
            <ListItemButton component={Link} to={entry.to} selected={entry.to === selectedTo}>
                <ListItemIcon>{entry.icon}</ListItemIcon>
                <ListItemText primary={entry.label} />
            </ListItemButton>
        </ListItem>
    );

    return (
        <ResponsiveDrawer open={open} onClose={onClose} onOpen={onOpen}>
            <Box className='prismeNav prismeAdminNav'>
                <Link to='/home' className='prismeWordmark' aria-label='Prisme'>PRISME</Link>
                <div className='prismeNavCaption'>{globalize.translate('PrismeAdmin')}</div>
                {groups.map(group => {
                    if (group.collapsible) {
                        const isOpen = openGroups.has(group.id);
                        return (
                            <List key={group.id} disablePadding>
                                <GroupToggle
                                    id={group.id}
                                    title={group.title}
                                    isOpen={isOpen}
                                    onToggle={toggleGroup}
                                />
                                <Collapse in={isOpen} timeout={150} unmountOnExit>
                                    <List disablePadding>{group.entries.map(renderEntry)}</List>
                                </Collapse>
                            </List>
                        );
                    }
                    return (
                        <List
                            key={group.id}
                            disablePadding
                            aria-labelledby={group.title ? `admin-${group.id}` : undefined}
                            subheader={group.title ? (
                                <ListSubheader component='div' id={`admin-${group.id}`}>
                                    {group.title}
                                </ListSubheader>
                            ) : undefined}
                        >
                            {group.entries.map(renderEntry)}
                        </List>
                    );
                })}
            </Box>
        </ResponsiveDrawer>
    );
};

export default AppDrawer;
