/**
 * Triggers a browser download for a fetched blob. Kept framework-free so any
 * component can save server-generated files (CSV exports, PDF invoices) that
 * were requested through {@code HttpClient} (so the auth header was applied).
 */
export function saveBlob(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = filename;
    anchor.click();
    URL.revokeObjectURL(url);
}
