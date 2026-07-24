import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { AuthService } from '@/app/core/auth/auth.service';
import { AppFloatingConfigurator } from '../../layout/component/app.floatingconfigurator';

@Component({
    selector: 'app-forgot-password',
    standalone: true,
    imports: [ButtonModule, InputTextModule, FormsModule, RouterModule, AppFloatingConfigurator],
    template: `
        <app-floating-configurator />
        <div class="bg-surface-50 dark:bg-surface-950 flex items-center justify-center min-h-screen min-w-screen overflow-hidden">
            <div class="flex flex-col items-center justify-center">
                <div style="border-radius: 56px; padding: 0.3rem; background: linear-gradient(180deg, var(--primary-color) 10%, rgba(33, 150, 243, 0) 30%)">
                    <div class="w-full bg-surface-0 dark:bg-surface-900 py-20 px-8 sm:px-20" style="border-radius: 53px">
                        <div class="text-center mb-8">
                            <div class="text-surface-900 dark:text-surface-0 text-3xl font-medium mb-4">Forgot password?</div>
                            <span class="text-muted-color font-medium">Enter your email and we'll send a reset link</span>
                        </div>
                        @if (sent()) {
                            <div class="flex items-center gap-2 mb-6 p-4 rounded-border bg-green-100 dark:bg-green-400/10 text-green-700 dark:text-green-300">
                                <i class="pi pi-check-circle"></i>
                                <span>If that email is registered, a reset link is on its way (check MailHog at :8025).</span>
                            </div>
                        } @else {
                            <label for="email" class="block text-surface-900 dark:text-surface-0 text-xl font-medium mb-2">Email</label>
                            <input pInputText id="email" type="text" placeholder="Email address" class="w-full md:w-120 mb-6" [(ngModel)]="email" (keyup.enter)="onSubmit()" [disabled]="loading()" />
                            <p-button label="Send reset link" icon="pi pi-envelope" styleClass="w-full" [loading]="loading()" (onClick)="onSubmit()"></p-button>
                        }
                        <div class="mt-6 text-center text-muted-color">
                            <a routerLink="/auth/login" class="text-primary font-medium cursor-pointer">Back to sign in</a>
                        </div>
                    </div>
                </div>
            </div>
        </div>
    `
})
export class ForgotPassword {
    private readonly authService = inject(AuthService);

    email = '';
    readonly loading = signal(false);
    readonly sent = signal(false);

    onSubmit(): void {
        if (!this.email.trim()) {
            return;
        }
        this.loading.set(true);
        // Endpoint always returns 200 (does not reveal whether the email exists).
        this.authService.forgotPassword(this.email.trim()).subscribe({
            next: () => {
                this.loading.set(false);
                this.sent.set(true);
            },
            error: () => {
                this.loading.set(false);
                this.sent.set(true);
            }
        });
    }
}
