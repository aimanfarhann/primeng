import { Component, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { Router } from '@angular/router';
import { CatalogService } from '@/app/core/catalog/catalog.service';

/** How many autocomplete suggestions the listbox shows at once. */
const SUGGESTION_LIMIT = 6;

/**
 * Product search with live suggestions, for the storefront header.
 *
 * Hand-rolled rather than `p-autocomplete` because the landing page's type
 * system is the point of the design and the themed widget cannot be made to
 * speak it. It follows the ARIA combobox pattern: arrow keys move the active
 * option, Enter accepts it, Escape closes the list.
 */
@Component({
    selector: 'app-product-search',
    standalone: true,
    template: `
        <form class="search" role="search" (submit)="submit($event)">
            <label class="visually-hidden" for="storefront-search">Search products</label>
            <input
                #field
                id="storefront-search"
                class="search__field"
                type="search"
                autocomplete="off"
                placeholder="Search products"
                role="combobox"
                aria-controls="storefront-suggestions"
                aria-autocomplete="list"
                [attr.aria-expanded]="open()"
                [attr.aria-activedescendant]="activeId()"
                (input)="onType($event)"
                (keydown)="onKey($event)"
                (blur)="close()"
            />
            <button class="search__go" type="submit" aria-label="Search">
                <i class="pi pi-search" aria-hidden="true"></i>
            </button>

            @if (open()) {
                <ul class="suggestions" id="storefront-suggestions" role="listbox" aria-label="Product suggestions">
                    @for (suggestion of suggestions(); track suggestion; let i = $index) {
                        <li class="suggestions__item" [id]="'suggestion-' + i" role="option" [attr.aria-selected]="i === active()" [class.is-active]="i === active()" (mousedown)="go(suggestion)">
                            {{ suggestion }}
                        </li>
                    }
                </ul>
            }
        </form>
    `,
    styles: `
        :host {
            flex: 1 1 auto;
            min-width: 0; /* so the header's cart and wishlist never get squeezed out */
            max-width: 420px;
            margin-left: auto;
        }

        .search {
            position: relative;
            display: flex;
            align-items: center;
            border: 2px solid var(--rule);
            border-radius: var(--radius);
            background: var(--counter);
            transition: border-color var(--speed) var(--ease);
        }

        .search:focus-within {
            border-color: var(--ink);
        }

        /* The field suppresses its own outline so the ring can be drawn around
           the whole control, field and submit button together. */
        .search:has(.search__field:focus-visible) {
            outline: 3px solid var(--stamp);
            outline-offset: 3px;
        }

        .search__field {
            flex: 1;
            width: 0;
            min-width: 0;
            padding: 0.625rem 0.75rem;
            min-height: 44px;
            border: 0;
            background: transparent;
            font-family: var(--body);
            font-size: 0.9375rem;
            color: var(--ink);
        }

        .search__field::placeholder {
            color: var(--muted);
        }

        .search__field:focus {
            outline: none;
        }

        .search__go {
            display: grid;
            place-items: center;
            width: 44px;
            min-height: 44px;
            border: 0;
            background: transparent;
            color: var(--ink);
            cursor: pointer;
        }

        .suggestions {
            position: absolute;
            top: calc(100% + 6px);
            left: -2px;
            right: -2px;
            margin: 0;
            padding: 0;
            list-style: none;
            background: var(--receipt);
            border: 2px solid var(--ink);
            border-radius: var(--radius);
            max-height: 15rem;
            overflow-y: auto;
        }

        .suggestions__item {
            padding: 0.625rem 0.875rem;
            font-family: var(--body);
            font-size: 0.9375rem;
            color: var(--ink);
            cursor: pointer;
        }

        .suggestions__item + .suggestions__item {
            border-top: 1px solid var(--counter);
        }

        .suggestions__item.is-active,
        .suggestions__item:hover {
            background: var(--stamp);
            color: var(--receipt);
        }
    `
})
export class ProductSearch {
    private readonly catalog = inject(CatalogService);
    private readonly router = inject(Router);

    private readonly field = viewChild.required<ElementRef<HTMLInputElement>>('field');

    readonly suggestions = signal<string[]>([]);
    readonly active = signal(-1);

    readonly open = computed(() => this.suggestions().length > 0);
    readonly activeId = computed(() => (this.active() >= 0 ? `suggestion-${this.active()}` : null));

    onType(event: Event): void {
        const term = (event.target as HTMLInputElement).value.trim();
        this.active.set(-1);
        if (!term) {
            this.suggestions.set([]);
            return;
        }
        this.catalog.autocomplete(term).subscribe((found) => this.suggestions.set(found.slice(0, SUGGESTION_LIMIT)));
    }

    onKey(event: KeyboardEvent): void {
        if (event.key === 'Escape') {
            this.close();
            return;
        }
        if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
            event.preventDefault();
            this.move(event.key === 'ArrowDown' ? 1 : -1);
            return;
        }
        if (event.key === 'Enter' && this.active() >= 0) {
            event.preventDefault();
            this.go(this.suggestions()[this.active()]);
        }
    }

    submit(event: Event): void {
        event.preventDefault();
        this.go(this.field().nativeElement.value);
    }

    go(term: string): void {
        const q = term.trim();
        this.close();
        this.router.navigate(['/shop/products'], { queryParams: q ? { q } : {} });
    }

    close(): void {
        this.suggestions.set([]);
        this.active.set(-1);
    }

    private move(step: number): void {
        const count = this.suggestions().length;
        if (!count) {
            return;
        }
        this.active.set((this.active() + step + count) % count);
    }
}
