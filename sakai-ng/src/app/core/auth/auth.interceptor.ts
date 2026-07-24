import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/**
 * Attaches the bearer token to outgoing requests and, on a 401, tears down the
 * session and sends the user back to the login page.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
    const authService = inject(AuthService);
    const router = inject(Router);
    const token = authService.getToken();

    const authorizedRequest = token
        ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
        : req;

    return next(authorizedRequest).pipe(
        catchError((error: HttpErrorResponse) => {
            const isLoginAttempt = req.url.includes('/auth/login');
            if (error.status === 401 && !isLoginAttempt) {
                authService.clearSession();
                router.navigate(['/auth/login']);
            }
            return throwError(() => error);
        })
    );
};
