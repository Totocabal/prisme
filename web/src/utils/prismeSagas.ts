import { ItemKind } from 'types/base/models/item-kind';
import type { ItemDto } from 'types/base/models/item-dto';

export interface PrismeSaga {
    sagaId: string;
    cover: ItemDto;
}

export function getTmdbSagaId(item: ItemDto) {
    const rawId = Object.entries(item.ProviderIds ?? {})
        .find(([provider]) => provider.toLowerCase() === 'tmdbcollection')?.[1];
    if (!rawId || !/^\d+$/.test(rawId)) return;
    const id = Number(rawId);
    if (Number.isSafeInteger(id) && id > 0) return String(id);
}

function releaseDate(item: ItemDto) {
    return item.PremiereDate?.slice(0, 10)
        || (item.ProductionYear ? `${item.ProductionYear}-01-01` : '9999-12-31');
}

export function orderPrismeMovies(items: ItemDto[]) {
    const movies = new Map<string, ItemDto>();
    for (const item of items) {
        if (item.Type === ItemKind.Movie && item.Id && !movies.has(item.Id)) movies.set(item.Id, item);
    }
    return Array.from(movies.values()).sort((first, second) => (
        releaseDate(first).localeCompare(releaseDate(second))
        || (first.SortName ?? first.Name ?? '').localeCompare(second.SortName ?? second.Name ?? '')
    ));
}

export function groupPrismeMovies(items: ItemDto[]): Array<PrismeSaga | ItemDto> {
    const groups = new Map<string, ItemDto[]>();
    for (const movie of orderPrismeMovies(items)) {
        const sagaId = getTmdbSagaId(movie);
        if (!sagaId) continue;
        const members = groups.get(sagaId);
        if (members) members.push(movie);
        else groups.set(sagaId, [movie]);
    }

    const entries: Array<PrismeSaga | ItemDto> = [];
    const displayed = new Set<string>();
    for (const item of items) {
        const sagaId = item.Type === ItemKind.Movie ? getTmdbSagaId(item) : undefined;
        const movies = sagaId ? groups.get(sagaId) : undefined;
        if (!sagaId || !movies || movies.length < 2) {
            entries.push(item);
        } else if (!displayed.has(sagaId)) {
            entries.push({ sagaId, cover: movies[0] });
            displayed.add(sagaId);
        }
    }
    return entries;
}
