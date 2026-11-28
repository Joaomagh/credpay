import { Routes } from '@angular/router';
import { inject } from '@angular/core';
import { AUTH_REQUIRED } from './auth-mode';
import { RegistrationPage } from './registration-page';
import { CreatePage } from './create-page';
import { LoginPage } from './login-page';
import { QueryPage } from './query-page';
import { clientsRequired, sessionRequired } from './session-context';
import { ClientsPage } from './clients-page';
import { BillCreatePage } from './bill-create-page';

export const consoleRoutes: Routes = [
  { path: 'entrar', component: LoginPage, title: 'Entrar · CredPay' },
  { path: 'criar-conta', component: RegistrationPage, title: 'Criar conta · CredPay' },
  { path: 'cadastros/clientes', component: ClientsPage, canActivate: [clientsRequired], title: 'Clientes · CredPay' },
  { path: 'financeiro/cobrancas/nova', component: BillCreatePage, canActivate: [clientsRequired], title: 'Nova cobrança · CredPay' },
  { path: 'nova', component: CreatePage, canActivate: [sessionRequired], title: 'Nova transação · CredPay' },
  { path: 'consultar', component: QueryPage, canActivate: [sessionRequired], title: 'Consultar · CredPay' },
  { path: '**', redirectTo: () => inject(AUTH_REQUIRED) ? 'cadastros/clientes' : 'nova' }
];
