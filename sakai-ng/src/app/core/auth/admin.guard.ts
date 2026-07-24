import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/**
 * Allows only ADMIN users. Non-admins go home; unauthenticated users to login.
 */
export const adminGuard: CanActivateFn = () => {
    const authService = inject(AuthService);
    const router = inject(Router);

    const user = authService.currentUser();
    if (user?.role === 'ADMIN') {
        return true;
    }
    return router.createUrlTree([user ? '/' : '/auth/login']);
};
