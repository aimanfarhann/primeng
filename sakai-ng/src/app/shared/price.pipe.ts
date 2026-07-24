import { Pipe, PipeTransform } from '@angular/core';

/**
 * The single source of truth for money formatting. Renders MYR as `RM 1,234.56`.
 * Every price in the app must go through this pipe (no inline formatting).
 */
@Pipe({ name: 'price', standalone: true })
export class PricePipe implements PipeTransform {
    transform(value: number | null | undefined): string {
        if (value == null) {
            return '—';
        }
        return 'RM ' + value.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    }
}
