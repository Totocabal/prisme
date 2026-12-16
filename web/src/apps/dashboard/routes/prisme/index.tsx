import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import Link from '@mui/material/Link';
import Paper from '@mui/material/Paper';
import Stack from '@mui/material/Stack';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import React, { type ChangeEvent, type FC, useCallback, useState } from 'react';

import {
    type PrismeService,
    type PrismeTestResult,
    usePrismeServices,
    useTestPrismeService,
    useUpdatePrismeServices
} from 'apps/dashboard/features/prisme/api';
import Loading from 'components/loading/LoadingComponent';
import Page from 'components/Page';
import globalize from 'lib/globalize';

interface ServiceCardProps {
    service: PrismeService
    name: string
    help: string
    keyUrl: string
    configured: boolean
    /** Modèle Gemini enregistré ; absent pour les autres services. */
    model?: string
}

const KEY_FIELD: Record<PrismeService, 'TmdbApiKey' | 'OmdbApiKey' | 'GeminiApiKey'> = {
    tmdb: 'TmdbApiKey',
    omdb: 'OmdbApiKey',
    gemini: 'GeminiApiKey'
};

/** Une clé : on peut en saisir une nouvelle, l'essayer, l'enregistrer ou la retirer, jamais la relire. */
const ServiceCard: FC<ServiceCardProps> = ({ service, name, help, keyUrl, configured, model }) => {
    const [ typedKey, setTypedKey ] = useState('');
    const [ typedModel, setTypedModel ] = useState(model ?? '');
    const [ result, setResult ] = useState<PrismeTestResult>();
    const test = useTestPrismeService();
    const update = useUpdatePrismeServices();

    const modelChanged = model !== undefined && typedModel.trim() !== '' && typedModel.trim() !== model;
    const canTest = configured || typedKey.trim() !== '';
    const canSave = typedKey.trim() !== '' || modelChanged;

    const onKeyChange = useCallback((e: ChangeEvent<HTMLInputElement>) => {
        setTypedKey(e.target.value);
        setResult(undefined);
    }, []);

    const onModelChange = useCallback((e: ChangeEvent<HTMLInputElement>) => {
        setTypedModel(e.target.value);
        setResult(undefined);
    }, []);

    const onTest = useCallback(() => {
        test.mutate(
            { service, apiKey: typedKey.trim() || undefined, model: model === undefined ? undefined : typedModel.trim() || undefined },
            {
                onSuccess: setResult,
                onError: () => setResult({ Ok: false, Message: globalize.translate('PrismeAdminTestFailed') })
            }
        );
    }, [ model, service, test, typedKey, typedModel ]);

    const onSave = useCallback(() => {
        update.mutate(
            {
                ...(typedKey.trim() ? { [KEY_FIELD[service]]: typedKey.trim() } : {}),
                ...(modelChanged ? { GeminiModel: typedModel.trim() } : {})
            },
            {
                onSuccess: () => {
                    setTypedKey('');
                    setResult({ Ok: true, Message: globalize.translate('SettingsSaved') });
                }
            }
        );
    }, [ modelChanged, service, typedKey, typedModel, update ]);

    const onRemove = useCallback(() => {
        update.mutate(
            { [KEY_FIELD[service]]: '' },
            {
                onSuccess: () => {
                    setTypedKey('');
                    setResult({ Ok: true, Message: globalize.translate('PrismeAdminKeyRemoved') });
                }
            }
        );
    }, [ service, update ]);

    return (
        <Paper className='prismeServiceCard' sx={{ p: 3 }}>
            <Stack spacing={2}>
                <Stack direction='row' spacing={2} alignItems='center' justifyContent='space-between'>
                    <Typography variant='h2'>{name}</Typography>
                    <Chip
                        size='small'
                        color={configured ? 'success' : 'default'}
                        label={globalize.translate(configured ? 'PrismeAdminKeyConfigured' : 'PrismeAdminKeyMissing')}
                    />
                </Stack>
                <Typography>{help}</Typography>
                <Link href={keyUrl} target='_blank' rel='noopener noreferrer'>
                    {globalize.translate('PrismeAdminGetKey')}
                </Link>

                <TextField
                    type='password'
                    autoComplete='off'
                    label={globalize.translate(configured ? 'PrismeAdminNewKey' : 'PrismeAdminKey')}
                    helperText={configured ? globalize.translate('PrismeAdminKeyKeep') : undefined}
                    value={typedKey}
                    onChange={onKeyChange}
                />

                {model !== undefined && (
                    <TextField
                        label={globalize.translate('PrismeAdminGeminiModel')}
                        helperText={globalize.translate('PrismeAdminGeminiModelHelp')}
                        value={typedModel}
                        onChange={onModelChange}
                    />
                )}

                {result && (
                    <Alert severity={result.Ok ? 'success' : 'error'}>{result.Message}</Alert>
                )}

                <Stack direction='row' spacing={1.5} flexWrap='wrap' useFlexGap>
                    <Button variant='outlined' onClick={onTest} disabled={!canTest || test.isPending}>
                        {globalize.translate(test.isPending ? 'PrismeAdminTesting' : 'PrismeAdminTest')}
                    </Button>
                    <Button onClick={onSave} disabled={!canSave || update.isPending}>
                        {globalize.translate('Save')}
                    </Button>
                    {configured && (
                        <Button color='error' variant='text' onClick={onRemove} disabled={update.isPending}>
                            {globalize.translate('PrismeAdminRemoveKey')}
                        </Button>
                    )}
                </Stack>
            </Stack>
        </Paper>
    );
};

export const Component = () => {
    const { data: status, isPending, isError } = usePrismeServices();

    if (isPending) {
        return <Loading />;
    }

    return (
        <Page
            id='prismeServicesPage'
            title={globalize.translate('PrismeAdminServices')}
            className='mainAnimatedPage type-interior'
        >
            <Box className='content-primary'>
                <Stack spacing={3}>
                    <Typography variant='h1'>{globalize.translate('PrismeAdminServices')}</Typography>
                    <Typography>{globalize.translate('PrismeAdminServicesHelp')}</Typography>

                    {isError || !status ? (
                        <Alert severity='warning'>{globalize.translate('PrismeAdminPluginMissing')}</Alert>
                    ) : (
                        <>
                            <ServiceCard
                                service='tmdb'
                                name='TMDb'
                                help={globalize.translate('PrismeAdminTmdbHelp')}
                                keyUrl='https://www.themoviedb.org/settings/api'
                                configured={status.Tmdb.Configured}
                            />
                            <ServiceCard
                                service='gemini'
                                name='Gemini'
                                help={globalize.translate('PrismeAdminGeminiHelp')}
                                keyUrl='https://aistudio.google.com/app/apikey'
                                configured={status.Gemini.Configured}
                                model={status.GeminiModel}
                            />
                            <ServiceCard
                                service='omdb'
                                name='OMDb'
                                help={globalize.translate('PrismeAdminOmdbHelp')}
                                keyUrl='https://www.omdbapi.com/apikey.aspx'
                                configured={status.Omdb.Configured}
                            />
                        </>
                    )}
                </Stack>
            </Box>
        </Page>
    );
};

Component.displayName = 'PrismeServicesPage';
