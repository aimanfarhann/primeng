import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { PasswordModule } from 'primeng/password';
import { AuthService } from '@/app/core/auth/auth.service';
import { AppFloatingConfigurator } from '../../layout/component/app.floatingconfigurator';

@Component({
    selector: 'app-reset-password',
    standalone: true,
    imports: [ButtonModule, PasswordModule, FormsModule, RouterModule, AppFloatingConfigurator],
    template: `
        <app-floating-configurator />
        <div class="bg-surface-50 dark:bg-surface-950 flex items-center justify-center min-h-screen min-w-screen overflow-hidden">
            <div class="flex flex-col items-center justify-center">
                <div style="border-radius: 56px; padding: 0.3rem; background: linear-gradient(180deg, var(--primary-color) 10%, rgba(33, 150, 243, 0) 30%)">
                    <div class="w-full bg-surface-0 dark:bg-surface-900 py-20 px-8 sm:px-20" style="border-radius: 53px">
                        <div class="text-center mb-8">
                            <div class="text-surface-900 dark:text-surface-0 text-3xl font-medium mb-4">Set a new password</div>
                        </div>
                        <label for="newpwd" class="block text-surface-900 dark:text-surface-0 font-medium text-xl mb-2">New password</label>
                        <p-password id="newpwd" [(ngModel)]="newPassword" placeholder="New password (min 8 chars)" [toggleMask]="true" styleClass="mb-4" [fluid]="true" [feedback]="true" [disabled]="loading()"></p-password>

                        @if (errorMessage()) {
                            <div class="flex items-center gap-2 my-6 p-4 rounded-border bg-red-100 dark:bg-red-400/10 text-red-700 dark:text-red-300">
                                <i class="pi pi-exclamation-triangle"></i><span>{{ errorMessage() }}</span>
                            </div>
                        }
                        <p-button label="Reset password" icon="pi pi-check" styleClass="w-full mt-4" [loading]="loading()" (onClick)="onSubmit()"></p-button>
                    </div>
                </div>
            </div>
        </div>
    `
})
export class ResetPassword {
    private readonly authService = inject(AuthService);
    private readonly route = inject(ActivatedRoute);
    private readonly router = inject(Router);

    private readonly token = this.route.snapshot.queryParamMap.get('token') ?? '';
    newPassword = '';
    readonly loading = signal(false);
    readonly errorMessage = signal<string | null>(null);

    onSubmit(): void {
        this.errorMessage.set(null);
        if (!this.token) {
            this.errorMessage.set('Missing reset token. Use the link from your email.');
            return;
        }
        if (this.newPassword.length < 8) {
            this.errorMessage.set('Password must be at least 8 characters.');
            return;
        }
        this.loading.set(true);
        this.authService.resetPassword(this.token, this.newPassword).subscribe({
            next: () => {
                this.loading.set(false);
                this.router.navigate(['/auth/login']);
            },
            error: (error) => {
                this.loading.set(false);
                this.errorMessage.set(
                    (error as { status?: number })?.status === 400
                        ? 'This reset link is invalid or has expired.'
                        : 'Could not reset password. Please try again.'
                );
            }
        });
    }
}
