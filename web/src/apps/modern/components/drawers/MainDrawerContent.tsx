import Box from '@mui/material/Box';
import Divider from '@mui/material/Divider';
import Icon from '@mui/material/Icon';
import List from '@mui/material/List';
import ListItem from '@mui/material/ListItem';
import ListItemButton from '@mui/material/ListItemButton';
import ListItemIcon from '@mui/material/ListItemIcon';
import ListItemText from '@mui/material/ListItemText';
import type { BaseItemDto } from '@jellyfin/sdk/lib/generated-client/models/base-item-dto';
import PrismeIcon from 'components/prisme/PrismeIcon';
import { usePrismeCategories } from 'hooks/api/usePrismeCategories';
import { iconOf, librariesOf, type PrismeCategory, singleNativeLibrary, webCategories } from 'lib/prisme/categories';
import React, { useMemo } from 'react';
import { Link, useLocation } from 'react-router-dom';

import ListItemLink from 'components/ListItemLink';
import { appRouter } from 'components/router/appRouter';
import { useUserViews } from 'hooks/api/useUserViews';
import { useApi } from 'hooks/useApi';
import { useWebConfig } from 'hooks/useWebConfig';
import globalize from 'lib/globalize';

import LibraryIcon from '../LibraryIcon';

const MainDrawerContent = () => {
    const { user } = useApi();
    const location = useLocation();
    const { data: userViewsData } = useUserViews({ userId: user?.Id });
    const userViews = userViewsData?.Items || [];
    // Catégories du plugin quand le serveur l'a ; sinon, la liste des médiathèques de Jellyfin.
    const { data: categoryList } = usePrismeCategories();
    const categories = useMemo(
        () => (categoryList ? webCategories(categoryList.Categories, userViews) : undefined),
        [ categoryList, userViews ]
    );
    const webConfig = useWebConfig();

    const isHomeSelected = location.pathname === '/home' && (!location.search || location.search === '?tab=0');

    const isAdmin = Boolean(user?.Policy?.IsAdministrator);

    // Même ordre que Prisme TV : les rubriques, puis Recherche et Réglages.
    return (
        <Box className='prismeNav'>
            <Link to='/home' className='prismeWordmark' aria-label='Prisme'>PRISME</Link>
            <List disablePadding>
                <ListItem disablePadding>
                    <ListItemLink to='/home' selected={isHomeSelected}>
                        <ListItemIcon>
                            <PrismeIcon name='home' />
                        </ListItemIcon>
                        <ListItemText primary={globalize.translate('Home')} />
                    </ListItemLink>
                </ListItem>
                {categories ? categories.map(category => (
                    <ListItem key={category.Id} disablePadding>
                        <ListItemLink to={categoryLink(category, userViews)}>
                            <ListItemIcon>
                                <PrismeIcon name={iconOf(category)} />
                            </ListItemIcon>
                            <ListItemText primary={category.Name} />
                        </ListItemLink>
                    </ListItem>
                )) : userViews.map(view => (
                    <ListItem key={view.Id} disablePadding>
                        <ListItemLink
                            to={appRouter.getRouteUrl(view, { context: view.CollectionType }).substring(1)}
                        >
                            <ListItemIcon>
                                <LibraryIcon item={view} />
                            </ListItemIcon>
                            <ListItemText primary={view.Name} />
                        </ListItemLink>
                    </ListItem>
                ))}
                <ListItem disablePadding>
                    <ListItemLink to='/search'>
                        <ListItemIcon>
                            <PrismeIcon name='search' />
                        </ListItemIcon>
                        <ListItemText primary={globalize.translate('Search')} />
                    </ListItemLink>
                </ListItem>
                <ListItem disablePadding>
                    <ListItemLink to='/home?tab=1'>
                        <ListItemIcon>
                            <PrismeIcon name='favorites' />
                        </ListItemIcon>
                        <ListItemText primary={globalize.translate('Favorites')} />
                    </ListItemLink>
                </ListItem>
                <ListItem disablePadding>
                    <ListItemLink to='/mypreferencesmenu'>
                        <ListItemIcon>
                            <PrismeIcon name='settings' />
                        </ListItemIcon>
                        <ListItemText primary={globalize.translate('Settings')} />
                    </ListItemLink>
                </ListItem>
            </List>

            {/* LIENS PERSONNALISÉS ET ADMINISTRATION */}
            {((!!webConfig.menuLinks && webConfig.menuLinks.length > 0) || isAdmin) && (
                <>
                    <Divider />
                    <List disablePadding>
                        {webConfig.menuLinks?.map(menuLink => (
                            <ListItem
                                key={`${menuLink.name}_${menuLink.url}`}
                                disablePadding
                            >
                                <ListItemButton
                                    component='a'
                                    href={menuLink.url}
                                    target='_blank'
                                    rel='noopener noreferrer'
                                >
                                    <ListItemIcon>
                                        <Icon>{menuLink.icon ?? 'link'}</Icon>
                                    </ListItemIcon>
                                    <ListItemText primary={menuLink.name} />
                                </ListItemButton>
                            </ListItem>
                        ))}
                        {isAdmin && (
                            <ListItem disablePadding>
                                <ListItemButton component='a' href='#/dashboard'>
                                    <ListItemIcon>
                                        <PrismeIcon name='dashboard' />
                                    </ListItemIcon>
                                    <ListItemText primary={globalize.translate('TabDashboard')} />
                                </ListItemButton>
                            </ListItem>
                        )}
                    </List>
                </>
            )}
        </Box>
    );
};

/** Picto Prisme (le même que sur la TV), dessiné par la feuille de style à partir du nom Material. */
/** Une médiathèque seule et du bon type s'ouvre sur sa page Jellyfin ; sinon, la grille de la catégorie. */
const categoryLink = (category: PrismeCategory, views: BaseItemDto[]) => {
    const library = singleNativeLibrary(category, librariesOf(category, views));
    return library ?
        appRouter.getRouteUrl(library, { context: library.CollectionType }).substring(1) :
        `prisme-category?id=${encodeURIComponent(category.Id)}`;
};

export default MainDrawerContent;
