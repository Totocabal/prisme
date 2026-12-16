import React, { type FC } from 'react';

/** Pictos dessinés pour Prisme (src/assets/prisme/icons) ; la feuille _prisme-icons.scss associe chaque nom à son fichier. */
export const PRISME_ICONS = [
    'activity', 'admin-live-tv', 'api-keys', 'auto-metadata', 'backups', 'books', 'branding', 'dashboard',
    'devices', 'dvr', 'expand', 'favorites', 'films', 'folder', 'general', 'home', 'image-missing', 'kodi',
    'libraries', 'live-tv', 'logs', 'metadata-editor', 'metadata-language', 'mixed', 'music', 'music-videos',
    'network', 'photos', 'playlists', 'plugin-page', 'plugins', 'presentation', 'previews', 'recommendations',
    'resume', 'review', 'sagas', 'sagas-recent', 'search', 'server-status', 'service-keys', 'settings', 'shows',
    'streaming', 'tasks', 'trailers', 'transcoding', 'users', 'youth'
] as const;

export type PrismeIconName = typeof PRISME_ICONS[number];

interface PrismeIconProps {
    name: PrismeIconName
    className?: string
}

/** Picto décoratif : le libellé voisin porte le sens, d'où aria-hidden. */
const PrismeIcon: FC<PrismeIconProps> = ({ name, className }) => (
    <span className={[ 'prismeIcon', `prismeIcon-${name}`, className ].filter(Boolean).join(' ')} aria-hidden='true' />
);

export default PrismeIcon;
