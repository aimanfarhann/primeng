import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { MessageService } from 'primeng/api';
import { catchError, throwError } from 'rxjs';

/**
 * Surfaces server errors as PrimeNG toasts, mapping RFC 7807 Problem Details to
 * a readable message. 401 is handled by the auth interceptor (refresh); form
 * validation (400) is shown inline by components, so both pass through quietly.
 */
export const errorInterceptor: HttpInterceptorFn = (req, next) => {
    const messageService = inject(MessageService);

    return next(req).pipe(
        catchError((error: HttpErrorResponse) => {
            const toastWorthy = error.status === 409 || error.status === 422 || error.status >= 500 || error.status === 0;
            if (toastWorthy) {
                const detail = error.error?.detail ?? (error.status === 0 ? 'Cannot reach the server.' : 'Something went wrong.');
                const title = error.error?.title ?? 'Error';
                messageService.add({ severity: 'error', summary: title, detail, life: 5000 });
            }
            return throwError(() => error);
        })
    );
};
