import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { PasswordModule } from 'primeng/password';
import { AuthService } from '@/app/core/auth/auth.service';
import { CartService } from '@/app/core/cart/cart.service';
import { AppFloatingConfigurator } from '../../layout/component/app.floatingconfigurator';

@Component({
    selector: 'app-register',
    standalone: true,
    imports: [ButtonModule, InputTextModule, PasswordModule, FormsModule, RouterModule, AppFloatingConfigurator],
    template: `
        <app-floating-configurator />
        <div class="bg-surface-50 dark:bg-surface-950 flex items-center justify-center min-h-screen min-w-screen overflow-hidden">
            <div class="flex flex-col items-center justify-center">
                <div style="border-radius: 56px; padding: 0.3rem; background: linear-gradient(180deg, var(--primary-color) 10%, rgba(33, 150, 243, 0) 30%)">
                    <div class="w-full bg-surface-0 dark:bg-surface-900 py-20 px-8 sm:px-20" style="border-radius: 53px">
                        <div class="text-center mb-8">
                            <div class="text-surface-900 dark:text-surface-0 text-3xl font-medium mb-4">Create your account</div>
                            <span class="text-muted-color font-medium">Join the Sakai Shop</span>
                        </div>
                        <div>
                            <label for="name" class="block text-surface-900 dark:text-surface-0 text-xl font-medium mb-2">Name</label>
                            <input pInputText id="name" type="text" placeholder="Full name" class="w-full md:w-120 mb-6" [(ngModel)]="name" [disabled]="loading()" />

                            <label for="email" class="block text-surface-900 dark:text-surface-0 text-xl font-medium mb-2">Email</label>
                            <input pInputText id="email" type="text" placeholder="Email address" class="w-full md:w-120 mb-6" [(ngModel)]="email" [disabled]="loading()" />

                            <label for="password" class="block text-surface-900 dark:text-surface-0 font-medium text-xl mb-2">Password</label>
                            <p-password id="password" [(ngModel)]="password" placeholder="Password (min 8 chars)" [toggleMask]="true" styleClass="mb-4" [fluid]="true" [feedback]="true" (keyup.enter)="onRegister()" [disabled]="loading()"></p-password>

                            @if (errorMessage()) {
                                <div class="flex items-center gap-2 my-6 p-4 rounded-border bg-red-100 dark:bg-red-400/10 text-red-700 dark:text-red-300" role="alert">
                                    <i class="pi pi-exclamation-triangle"></i>
                                    <span>{{ errorMessage() }}</span>
                                </div>
                            }

                            <p-button label="Create account" icon="pi pi-user-plus" styleClass="w-full mt-4" [loading]="loading()" (onClick)="onRegister()"></p-button>

                            <div class="mt-6 text-center text-muted-color">
                                Already have an account?
                                <a routerLink="/auth/login" class="text-primary font-medium cursor-pointer">Sign in</a>
                            </div>
                        </div>
                    </div>
                </div>
            </div>
        </div>
    `
})
export class Register {
    private readonly authService = inject(AuthService);
    private readonly cart = inject(CartService);
    private readonly router = inject(Router);

    name = '';
    email = '';
    password = '';

    readonly loading = signal(false);
    readonly errorMessage = signal<string | null>(null);

    onRegister(): void {
        this.errorMessage.set(null);
        if (!this.name.trim() || !this.email.trim() || this.password.length < 8) {
            this.errorMessage.set('Please provide your name, email, and a password of at least 8 characters.');
            return;
        }
        this.loading.set(true);
        this.authService.register({ name: this.name.trim(), email: this.email.trim(), password: this.password }).subscribe({
            next: () => {
                this.loading.set(false);
                this.cart.mergeAfterLogin();
                this.router.navigateByUrl('/');
            },
            error: (error) => {
                this.loading.set(false);
                this.errorMessage.set(this.resolveError(error));
            }
        });
    }

    private resolveError(error: unknown): string {
        const status = (error as { status?: number })?.status;
        if (status === 409) {
            return 'An account with this email already exists.';
        }
        if (status === 0) {
            return 'Cannot reach the server. Is the backend running on port 8080?';
        }
        return 'Registration failed. Please check your details and try again.';
    }
}
