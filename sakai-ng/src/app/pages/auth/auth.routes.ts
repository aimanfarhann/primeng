import { Routes } from '@angular/router';
import { Access } from './access';
import { Error } from './error';
import { ForgotPassword } from './forgotpassword';
import { Login } from './login';
import { Register } from './register';
import { ResetPassword } from './resetpassword';

export default [
    { path: 'access', component: Access },
    { path: 'error', component: Error },
    { path: 'login', component: Login },
    { path: 'register', component: Register },
    { path: 'forgot-password', component: ForgotPassword },
    { path: 'reset-password', component: ResetPassword }
] as Routes;
