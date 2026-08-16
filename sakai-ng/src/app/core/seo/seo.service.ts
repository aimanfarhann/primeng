import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';

export interface PageSeo {
    title: string;
    description: string;
    /** Path (e.g. "/shop/foo") for the canonical URL; defaults to the current path. */
    canonicalPath?: string;
    /** OpenGraph type; defaults to "website" ("product" for product pages). */
    ogType?: string;
}

/**
 * Per-route SEO: title, meta description, OpenGraph tags, a canonical link, and
 * JSON-LD structured data injected into the document head. This is client-side
 * — crawlers that execute JS will see it; full first-paint parity needs SSR
 * (the documented structural gap, see docs/DECISIONS.md).
 */
@Injectable({ providedIn: 'root' })
export class SeoService {
    private readonly title = inject(Title);
    private readonly meta = inject(Meta);
    private readonly document = inject(DOCUMENT);

    setPage(seo: PageSeo): void {
        this.title.setTitle(seo.title);
        this.meta.updateTag({ name: 'description', content: seo.description });
        this.meta.updateTag({ property: 'og:title', content: seo.title });
        this.meta.updateTag({ property: 'og:description', content: seo.description });
        this.meta.updateTag({ property: 'og:type', content: seo.ogType ?? 'website' });
        this.setCanonical(seo.canonicalPath);
    }

    setCanonical(path?: string): void {
        const origin = this.document.defaultView?.location.origin ?? '';
        const href = origin + (path ?? this.document.defaultView?.location.pathname ?? '');
        let link = this.document.head.querySelector<HTMLLinkElement>('link[rel="canonical"]');
        if (!link) {
            link = this.document.createElement('link');
            link.setAttribute('rel', 'canonical');
            this.document.head.appendChild(link);
        }
        link.setAttribute('href', href);
        this.meta.updateTag({ property: 'og:url', content: href });
    }

    /** Inserts or replaces a JSON-LD script tag identified by {@code id}. */
    setJsonLd(id: string, data: Record<string, unknown>): void {
        const elementId = `ld-${id}`;
        let script = this.document.getElementById(elementId) as HTMLScriptElement | null;
        if (!script) {
            script = this.document.createElement('script');
            script.type = 'application/ld+json';
            script.id = elementId;
            this.document.head.appendChild(script);
        }
        script.textContent = JSON.stringify(data);
    }

    clearJsonLd(id: string): void {
        this.document.getElementById(`ld-${id}`)?.remove();
    }
}
