import type { BaseItemDto } from '@jellyfin/sdk/lib/generated-client/models/base-item-dto';

/** Ce qui manque à une fiche, du plus visible au moins visible sur les applis Prisme. */
export type ReviewIssue = 'logo' | 'poster' | 'backdrop';

export const REVIEW_ISSUES: readonly ReviewIssue[] = [ 'logo', 'poster', 'backdrop' ];

export const REVIEW_ITEM_TYPES = [ 'Movie', 'Series', 'BoxSet' ] as const;

export interface ReviewEntry {
    item: BaseItemDto
    issues: ReviewIssue[]
}

/**
 * Manques d'une fiche. Une saga sans logo n'en est pas un : la TV reprend celui de son premier film,
 * comme Prisme Mobile.
 */
export const issuesOf = (item: BaseItemDto): ReviewIssue[] => {
    const issues: ReviewIssue[] = [];
    if (item.Type !== 'BoxSet' && !item.ImageTags?.Logo) issues.push('logo');
    if (!item.ImageTags?.Primary) issues.push('poster');
    if (!item.BackdropImageTags?.length) issues.push('backdrop');
    return issues;
};

/** Fiches à reprendre, triées par nom ; les fiches complètes sont écartées. */
export const findReviewEntries = (items: readonly BaseItemDto[]): ReviewEntry[] => items
    .map(item => ({ item, issues: issuesOf(item) }))
    .filter(entry => entry.issues.length > 0)
    .sort((a, b) => (a.item.SortName ?? a.item.Name ?? '').localeCompare(b.item.SortName ?? b.item.Name ?? '', 'fr'));

export const countByIssue = (entries: readonly ReviewEntry[]): Record<ReviewIssue, number> => {
    const counts: Record<ReviewIssue, number> = { logo: 0, poster: 0, backdrop: 0 };
    for (const entry of entries) {
        for (const issue of entry.issues) counts[issue]++;
    }
    return counts;
};
