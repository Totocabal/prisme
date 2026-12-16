import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import FormControlLabel from '@mui/material/FormControlLabel';
import FormHelperText from '@mui/material/FormHelperText';
import Link from '@mui/material/Link';
import Stack from '@mui/material/Stack';
import Switch from '@mui/material/Switch';
import Typography from '@mui/material/Typography';
import React, { type ChangeEvent, useCallback } from 'react';
import { Link as RouterLink } from 'react-router-dom';

import {
    useClearPrismeRecommendations,
    usePrismeServices,
    useUpdatePrismeServices
} from 'apps/dashboard/features/prisme/api';
import Loading from 'components/loading/LoadingComponent';
import Page from 'components/Page';
import globalize from 'lib/globalize';

export const Component = () => {
    const { data: status, isPending, isError } = usePrismeServices();
    const update = useUpdatePrismeServices();
    const clear = useClearPrismeRecommendations();

    // Effet immédiat, comme le réglage équivalent de l'appli TV : pas de bouton « Enregistrer ».
    const onToggle = useCallback((e: ChangeEvent<HTMLInputElement>) => {
        update.mutate({ RecommendationsEnabled: e.target.checked });
    }, [ update ]);

    const onClear = useCallback(() => {
        clear.mutate();
    }, [ clear ]);

    if (isPending) {
        return <Loading />;
    }

    return (
        <Page
            id='prismeRecommendationsPage'
            title={globalize.translate('PrismeAdminRecommendations')}
            className='mainAnimatedPage type-interior'
        >
            <Box className='content-primary'>
                <Stack spacing={3}>
                    <Typography variant='h1'>{globalize.translate('PrismeAdminRecommendations')}</Typography>
                    <Typography>{globalize.translate('PrismeAdminRecommendationsHelp')}</Typography>

                    {isError || !status ? (
                        <Alert severity='warning'>{globalize.translate('PrismeAdminPluginMissing')}</Alert>
                    ) : (
                        <>
                            {!status.Gemini.Configured && (
                                <Alert severity='info'>
                                    {globalize.translate('PrismeAdminRecommendationsNeedKey')}{' '}
                                    <Link component={RouterLink} to='/dashboard/prisme'>
                                        {globalize.translate('PrismeAdminServices')}
                                    </Link>
                                </Alert>
                            )}

                            <div>
                                <FormControlLabel
                                    control={
                                        <Switch
                                            checked={status.RecommendationsEnabled}
                                            onChange={onToggle}
                                            disabled={update.isPending}
                                        />
                                    }
                                    label={globalize.translate('PrismeAdminRecommendationsEnable')}
                                />
                                <FormHelperText>{globalize.translate('PrismeAdminRecommendationsEnableHelp')}</FormHelperText>
                            </div>

                            <Typography variant='h2'>{globalize.translate('PrismeAdminCache')}</Typography>
                            <Typography>
                                {globalize.translate('PrismeAdminCacheCount', status.CachedRecommendations)}
                            </Typography>
                            {clear.isSuccess && (
                                <Alert severity='success'>{globalize.translate('PrismeAdminCacheCleared')}</Alert>
                            )}
                            <div>
                                <Button
                                    variant='outlined'
                                    onClick={onClear}
                                    disabled={clear.isPending || status.CachedRecommendations === 0}
                                >
                                    {globalize.translate('PrismeAdminClearCache')}
                                </Button>
                            </div>
                        </>
                    )}
                </Stack>
            </Box>
        </Page>
    );
};

Component.displayName = 'PrismeRecommendationsPage';
