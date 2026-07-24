const KEY = 'sakai_recently_viewed';
const MAX = 10;

/** Records a product slug as recently viewed (most-recent first, deduped, capped at 10). */
export function recordRecentlyViewed(slug: string): void {
    if (!slug) {
        return;
    }
    try {
        const existing: string[] = JSON.parse(localStorage.getItem(KEY) ?? '[]');
        const next = [slug, ...existing.filter((s) => s !== slug)].slice(0, MAX);
        localStorage.setItem(KEY, JSON.stringify(next));
    } catch {
        // localStorage unavailable — recently-viewed is best-effort.
    }
}

export function recentlyViewedSlugs(): string[] {
    try {
        return JSON.parse(localStorage.getItem(KEY) ?? '[]');
    } catch {
        return [];
    }
}
