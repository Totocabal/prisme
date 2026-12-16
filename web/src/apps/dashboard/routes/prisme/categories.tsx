import type { VirtualFolderInfo } from '@jellyfin/sdk/lib/generated-client/models/virtual-folder-info';
import ArrowDownward from '@mui/icons-material/ArrowDownward';
import ArrowUpward from '@mui/icons-material/ArrowUpward';
import DragIndicator from '@mui/icons-material/DragIndicator';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Chip from '@mui/material/Chip';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import FormGroup from '@mui/material/FormGroup';
import FormLabel from '@mui/material/FormLabel';
import IconButton from '@mui/material/IconButton';
import Paper from '@mui/material/Paper';
import Radio from '@mui/material/Radio';
import RadioGroup from '@mui/material/RadioGroup';
import Stack from '@mui/material/Stack';
import TextField from '@mui/material/TextField';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Typography from '@mui/material/Typography';
import React, { type ChangeEvent, type FC, type MouseEvent, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import Sortable from 'sortablejs';

import { useVirtualFolders } from 'apps/dashboard/features/libraries/api/useVirtualFolders';
import ConfirmDialog from 'components/ConfirmDialog';
import Loading from 'components/loading/LoadingComponent';
import Page from 'components/Page';
import PrismeIcon from 'components/prisme/PrismeIcon';
import { usePrismeCategories, useResetPrismeCategories, useSavePrismeCategories } from 'hooks/api/usePrismeCategories';
import globalize from 'lib/globalize';
import {
    CATEGORY_ICONS,
    type CategoryContent,
    iconOf,
    moveItem,
    normalizeId,
    type PrismeCategory,
    unclassifiedLibraries
} from 'lib/prisme/categories';

const CONTENT_LABELS: Record<CategoryContent, string> = {
    Movies: 'PrismeCategoryContentMovies',
    Shows: 'PrismeCategoryContentShows',
    Both: 'PrismeCategoryContentBoth'
};

type Support = 'ShowOnTv' | 'ShowOnMobile' | 'ShowOnWeb';
const SUPPORTS: [Support, string][] = [
    [ 'ShowOnTv', 'PrismeCategoryTv' ],
    [ 'ShowOnMobile', 'PrismeCategoryMobile' ],
    [ 'ShowOnWeb', 'PrismeCategoryWeb' ]
];

const newCategory = (): PrismeCategory => ({
    Id: '', Name: '', Icon: 'folder', Content: 'Movies', LibraryIds: [],
    ShowOnTv: true, ShowOnMobile: true, ShowOnWeb: true
});

interface RowProps {
    category: PrismeCategory
    index: number
    count: number
    libraryCount: number
    onMove: (from: number, to: number) => void
    onEdit: (index: number) => void
}

const CategoryRow: FC<RowProps> = ({ category, index, count, libraryCount, onMove, onEdit }) => {
    const moveUp = useCallback(() => onMove(index, index - 1), [ index, onMove ]);
    const moveDown = useCallback(() => onMove(index, index + 1), [ index, onMove ]);
    const edit = useCallback(() => onEdit(index), [ index, onEdit ]);

    return (
        <Paper className='prismeCategoryRow' data-id={category.Id}>
            <Stack direction='row' spacing={1.5} alignItems='center' sx={{ px: 1.5, py: 1.25 }}>
                <span className='prismeCategoryHandle' title={globalize.translate('PrismeCategoryDrag')}>
                    <DragIndicator />
                </span>
                <PrismeIcon name={iconOf(category)} />
                <Box sx={{ flex: 1, minWidth: 0 }}>
                    <Typography noWrap fontWeight={600}>{category.Name}</Typography>
                    <Typography variant='body2' color='text.secondary' noWrap>
                        {globalize.translate(CONTENT_LABELS[category.Content])}
                        {' · '}
                        {globalize.translate('PrismeCategoryLibraryCount', libraryCount)}
                    </Typography>
                </Box>
                <Stack direction='row' spacing={0.75} sx={{ display: { xs: 'none', sm: 'flex' } }}>
                    {SUPPORTS.map(([ key, label ]) => (
                        <Chip
                            key={key}
                            size='small'
                            label={globalize.translate(label)}
                            color={category[key] ? 'primary' : 'default'}
                            variant={category[key] ? 'filled' : 'outlined'}
                        />
                    ))}
                </Stack>
                <IconButton
                    size='small'
                    onClick={moveUp}
                    disabled={index === 0}
                    aria-label={globalize.translate('PrismeCategoryUp', category.Name)}
                >
                    <ArrowUpward fontSize='small' />
                </IconButton>
                <IconButton
                    size='small'
                    onClick={moveDown}
                    disabled={index === count - 1}
                    aria-label={globalize.translate('PrismeCategoryDown', category.Name)}
                >
                    <ArrowDownward fontSize='small' />
                </IconButton>
                <Button size='small' variant='outlined' onClick={edit}>{globalize.translate('Edit')}</Button>
            </Stack>
        </Paper>
    );
};

interface DialogProps {
    initial: PrismeCategory
    isNew: boolean
    canDelete: boolean
    libraries: VirtualFolderInfo[]
    onClose: () => void
    onSave: (category: PrismeCategory) => void
    onDelete: () => void
}

const CategoryDialog: FC<DialogProps> = ({ initial, isNew, canDelete, libraries, onClose, onSave, onDelete }) => {
    const [ draft, setDraft ] = useState(initial);
    const selected = useMemo(() => new Set(draft.LibraryIds.map(normalizeId)), [ draft.LibraryIds ]);

    const onName = useCallback((e: ChangeEvent<HTMLInputElement>) => {
        const name = e.target.value;
        setDraft(d => ({ ...d, Name: name }));
    }, []);
    const onIcon = useCallback((_e: MouseEvent<HTMLElement>, icon: string | null) => {
        if (icon) setDraft(d => ({ ...d, Icon: icon }));
    }, []);
    const onContent = useCallback((e: ChangeEvent<HTMLInputElement>) => {
        const content = e.target.value as CategoryContent;
        setDraft(d => ({ ...d, Content: content }));
    }, []);
    const onLibrary = useCallback((e: ChangeEvent<HTMLInputElement>) => {
        const id = normalizeId(e.target.name);
        const checked = e.target.checked;
        setDraft(d => ({
            ...d,
            LibraryIds: checked ?
                [ ...d.LibraryIds.filter(x => normalizeId(x) !== id), id ] :
                d.LibraryIds.filter(x => normalizeId(x) !== id)
        }));
    }, []);
    const onSupport = useCallback((e: ChangeEvent<HTMLInputElement>) => {
        const key = e.target.name as Support;
        const checked = e.target.checked;
        setDraft(d => ({ ...d, [key]: checked }));
    }, []);
    const save = useCallback(() => onSave({ ...draft, Name: draft.Name.trim() }), [ draft, onSave ]);

    const nameMissing = draft.Name.trim().length === 0;

    return (
        <Dialog open onClose={onClose} fullWidth maxWidth='sm'>
            <DialogTitle>
                {globalize.translate(isNew ? 'PrismeCategoryAdd' : 'PrismeCategoryEdit')}
            </DialogTitle>
            <DialogContent>
                <Stack spacing={3} sx={{ pt: 1 }}>
                    <TextField
                        label={globalize.translate('LabelName')}
                        value={draft.Name}
                        onChange={onName}
                        slotProps={{ htmlInput: { maxLength: 40 } }}
                        required
                    />

                    <div>
                        <FormLabel component='legend'>{globalize.translate('PrismeCategoryIcon')}</FormLabel>
                        <ToggleButtonGroup
                            exclusive
                            value={iconOf(draft)}
                            onChange={onIcon}
                            className='prismeCategoryIcons'
                        >
                            {CATEGORY_ICONS.map(icon => (
                                <ToggleButton key={icon} value={icon} aria-label={icon} title={icon}>
                                    <PrismeIcon name={icon} />
                                </ToggleButton>
                            ))}
                        </ToggleButtonGroup>
                    </div>

                    <div>
                        <FormLabel component='legend'>{globalize.translate('PrismeCategoryContent')}</FormLabel>
                        <RadioGroup row value={draft.Content} onChange={onContent}>
                            {(Object.keys(CONTENT_LABELS) as CategoryContent[]).map(content => (
                                <FormControlLabel
                                    key={content}
                                    value={content}
                                    control={<Radio />}
                                    label={globalize.translate(CONTENT_LABELS[content])}
                                />
                            ))}
                        </RadioGroup>
                    </div>

                    <div>
                        <FormLabel component='legend'>{globalize.translate('HeaderLibraries')}</FormLabel>
                        <FormGroup>
                            {libraries.map(library => (
                                <FormControlLabel
                                    key={library.ItemId}
                                    control={
                                        <Checkbox
                                            name={library.ItemId ?? ''}
                                            checked={!!library.ItemId && selected.has(normalizeId(library.ItemId))}
                                            onChange={onLibrary}
                                        />
                                    }
                                    label={library.Name}
                                />
                            ))}
                        </FormGroup>
                    </div>

                    <div>
                        <FormLabel component='legend'>{globalize.translate('PrismeCategorySupports')}</FormLabel>
                        <FormGroup row>
                            {SUPPORTS.map(([ key, label ]) => (
                                <FormControlLabel
                                    key={key}
                                    control={<Checkbox name={key} checked={draft[key]} onChange={onSupport} />}
                                    label={globalize.translate(label)}
                                />
                            ))}
                        </FormGroup>
                    </div>
                </Stack>
            </DialogContent>
            <DialogActions>
                {!isNew && (
                    <Button color='error' onClick={onDelete} disabled={!canDelete} sx={{ mr: 'auto' }}>
                        {globalize.translate('Delete')}
                    </Button>
                )}
                <Button onClick={onClose}>{globalize.translate('ButtonCancel')}</Button>
                <Button variant='contained' onClick={save} disabled={nameMissing}>{globalize.translate('ButtonOk')}</Button>
            </DialogActions>
        </Dialog>
    );
};

export const Component = () => {
    const { data, isPending, isError } = usePrismeCategories();
    const { data: virtualFolders } = useVirtualFolders();
    const save = useSavePrismeCategories();
    const reset = useResetPrismeCategories();

    const [ draft, setDraft ] = useState<PrismeCategory[] | null>(null);
    const [ editing, setEditing ] = useState<number | 'new' | null>(null);
    const [ confirmReset, setConfirmReset ] = useState(false);
    const listRef = useRef<HTMLDivElement>(null);

    const categories = useMemo(() => draft ?? data?.Categories ?? [], [ draft, data ]);
    const libraries = useMemo(() => virtualFolders ?? [], [ virtualFolders ]);
    const unclassified = useMemo(() => unclassifiedLibraries(categories, libraries), [ categories, libraries ]);
    const accessible = useMemo(() => new Set(libraries.map(l => normalizeId(l.ItemId ?? ''))), [ libraries ]);

    const onMove = useCallback((from: number, to: number) => {
        setDraft(moveItem(categories, from, to));
    }, [ categories ]);

    // Glisser-déposer : SortableJS déplace la ligne dans le DOM ; on l'y remet et React applique le nouvel ordre.
    useEffect(() => {
        const element = listRef.current;
        if (!element) return;
        const sortable = Sortable.create(element, {
            handle: '.prismeCategoryHandle',
            animation: 150,
            onEnd: event => {
                const { item, from, oldIndex, newIndex } = event;
                if (oldIndex === undefined || newIndex === undefined || oldIndex === newIndex) return;
                from.removeChild(item);
                from.insertBefore(item, from.children[oldIndex] ?? null);
                onMove(oldIndex, newIndex);
            }
        });
        return () => sortable.destroy();
    }, [ onMove, categories.length ]);

    const onEdit = useCallback((index: number) => setEditing(index), []);
    const onAdd = useCallback(() => setEditing('new'), []);
    const onCloseDialog = useCallback(() => setEditing(null), []);

    const onSaveCategory = useCallback((category: PrismeCategory) => {
        setDraft(editing === 'new' ?
            [ ...categories, category ] :
            categories.map((c, i) => (i === editing ? category : c)));
        setEditing(null);
    }, [ categories, editing ]);

    const onDeleteCategory = useCallback(() => {
        setDraft(categories.filter((_c, i) => i !== editing));
        setEditing(null);
    }, [ categories, editing ]);

    const onSaveAll = useCallback(() => {
        save.mutate(categories, { onSuccess: () => setDraft(null) });
    }, [ categories, save ]);

    const onCancel = useCallback(() => setDraft(null), []);
    const onAskReset = useCallback(() => setConfirmReset(true), []);
    const onCloseReset = useCallback(() => setConfirmReset(false), []);
    const onReset = useCallback(() => {
        setConfirmReset(false);
        reset.mutate(undefined, { onSuccess: () => setDraft(null) });
    }, [ reset ]);

    if (isPending) {
        return <Loading />;
    }

    const editedCategory = typeof editing === 'number' ? categories[editing] : undefined;

    return (
        <Page
            id='prismeCategoriesPage'
            title={globalize.translate('PrismeAdminCategories')}
            className='mainAnimatedPage type-interior'
        >
            <ConfirmDialog
                open={confirmReset}
                title={globalize.translate('PrismeCategoryReset')}
                text={globalize.translate('PrismeCategoryResetConfirm')}
                onConfirm={onReset}
                onCancel={onCloseReset}
                confirmButtonText={globalize.translate('PrismeCategoryReset')}
                confirmButtonColor='error'
            />
            {editing !== null && (
                <CategoryDialog
                    initial={editedCategory ?? newCategory()}
                    isNew={editing === 'new'}
                    canDelete={categories.length > 1}
                    libraries={libraries}
                    onClose={onCloseDialog}
                    onSave={onSaveCategory}
                    onDelete={onDeleteCategory}
                />
            )}
            <Box className='content-primary'>
                <Stack spacing={3}>
                    <Typography variant='h1'>{globalize.translate('PrismeAdminCategories')}</Typography>
                    <Typography>{globalize.translate('PrismeCategoriesHelp')}</Typography>

                    {isError || !data ? (
                        <Alert severity='warning'>{globalize.translate('PrismeAdminPluginMissing')}</Alert>
                    ) : (
                        <>
                            {data.IsDefault && !draft && (
                                <Alert severity='info'>{globalize.translate('PrismeCategoriesDefault')}</Alert>
                            )}
                            {unclassified.length > 0 && (
                                <Alert severity='info'>
                                    {globalize.translate('PrismeCategoriesUnclassified', unclassified.map(l => l.Name).join(', '))}
                                </Alert>
                            )}

                            <Stack ref={listRef} spacing={1}>
                                {categories.map((category, index) => (
                                    <CategoryRow
                                        key={category.Id || `new-${index}`}
                                        category={category}
                                        index={index}
                                        count={categories.length}
                                        libraryCount={category.LibraryIds.filter(id => accessible.has(normalizeId(id))).length}
                                        onMove={onMove}
                                        onEdit={onEdit}
                                    />
                                ))}
                            </Stack>

                            <div>
                                <Button variant='outlined' onClick={onAdd}>{globalize.translate('PrismeCategoryAdd')}</Button>
                            </div>

                            {save.isError && <Alert severity='error'>{globalize.translate('PrismeCategoriesSaveError')}</Alert>}
                            {save.isSuccess && !draft && <Alert severity='success'>{globalize.translate('PrismeCategoriesSaved')}</Alert>}

                            <Stack direction='row' spacing={1.5} flexWrap='wrap' useFlexGap>
                                <Button variant='contained' onClick={onSaveAll} disabled={!draft || save.isPending}>
                                    {globalize.translate('Save')}
                                </Button>
                                <Button onClick={onCancel} disabled={!draft}>{globalize.translate('ButtonCancel')}</Button>
                                <Button color='error' onClick={onAskReset} disabled={data.IsDefault && !draft} sx={{ ml: 'auto' }}>
                                    {globalize.translate('PrismeCategoryReset')}
                                </Button>
                            </Stack>
                        </>
                    )}
                </Stack>
            </Box>
        </Page>
    );
};

Component.displayName = 'PrismeCategoriesPage';
