/**
 * Shared authentication types mirroring the backend DTOs.
 */

export type UserRole = 'CUSTOMER' | 'ADMIN';

export interface AuthUser {
    id: string;
    name: string;
    email: string;
    role: UserRole;
}

export interface LoginRequest {
    email: string;
    password: string;
}

export interface RegisterRequest {
    name: string;
    email: string;
    password: string;
}

export interface AuthResponse {
    token: string;
    tokenType: string;
    expiresInMs: number;
    user: AuthUser;
}
