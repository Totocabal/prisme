export function getNextLibraryOffset(offset: number, count: number, limit?: number, total?: number) {
    if (!limit || !count) return;
    const next = offset + count;
    const hasMore = total ? next < total : count >= limit;
    return hasMore ? next : undefined;
}
