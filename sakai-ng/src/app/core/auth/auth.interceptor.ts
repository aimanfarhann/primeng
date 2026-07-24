import { HttpErrorResponse, HttpEvent, HttpHandlerFn, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, map, shareReplay, switchMap, take, tap, throwError } from 'rxjs';
import { AuthService } from './auth.service';

// Shared across concurrent requests so a burst of 401s triggers a single refresh.
let refreshInFlight: Observable<string> | null = null;

function isAuthEndpoint(url: string): boolean {
    return (
        url.includes('/auth/login') ||
        url.includes('/auth/refresh') ||
        url.includes('/auth/register') ||
        url.includes('/auth/logout')
    );
}

/**
 * Attaches the bearer token, and on a 401 for a non-auth endpoint transparently
 * refreshes the access token (via the httpOnly refresh cookie) and retries the
 * request once. If refresh fails, the session is cleared and the user is sent
 * to the login page.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
    const authService = inject(AuthService);
    const router = inject(Router);

    const token = authService.getToken();
    const authorized = token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;

    return next(authorized).pipe(
        catchError((error: HttpErrorResponse) => {
            if (error.status === 401 && !isAuthEndpoint(req.url)) {
                return handleUnauthorized(req, next, authService, router);
            }
            return throwError(() => error);
        })
    );
};

function handleUnauthorized(
    req: HttpRequest<unknown>,
    next: HttpHandlerFn,
    authService: AuthService,
    router: Router
): Observable<HttpEvent<unknown>> {
    if (!refreshInFlight) {
        refreshInFlight = authService.refresh().pipe(
            map((response) => response.token),
            // Reset once the refresh settles so a later 401 can refresh again.
            tap({ next: () => queueMicrotask(() => (refreshInFlight = null)), error: () => (refreshInFlight = null) }),
            shareReplay(1)
        );
    }

    return refreshInFlight.pipe(
        take(1),
        switchMap((newToken) => next(req.clone({ setHeaders: { Authorization: `Bearer ${newToken}` } }))),
        catchError((error) => {
            authService.clearSession();
            router.navigate(['/auth/login']);
            return throwError(() => error);
        })
    );
}
