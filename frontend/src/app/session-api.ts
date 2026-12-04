import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { catchError, map, of, switchMap, throwError, timeout } from 'rxjs';
import { UUID } from './transaction';

export interface AccountSession { id: string; usuario: string; csrf: string }

/** Limites e retenção que a API aplica na demonstração pública; ausente quando ela não os aplica. */
export interface DemoPolicy { clientes: number; cobrancas: number; inatividadeDias: number }

function demoPolicy(value: unknown): DemoPolicy | null {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return null;
  const {clientes, cobrancas, inatividadeDias} = value as Record<string, unknown>;
  const valid = (n: unknown): n is number => typeof n === 'number' && Number.isInteger(n) && n > 0 && n <= 10_000;
  return valid(clientes) && valid(cobrancas) && valid(inatividadeDias) ? {clientes, cobrancas, inatividadeDias} : null;
}

function object(value: unknown): Record<string, unknown> {
  if (!value || typeof value !== 'object' || Array.isArray(value)) throw new Error('Resposta de sessão inválida.');
  return value as Record<string, unknown>;
}

// Cadastro e login calculam PBKDF2 na API (segundos com 0,1 CPU no Render Free); o proxy espera até 25 s.
const passwordHashTimeout = 26_000;

@Injectable({ providedIn: 'root' })
export class SessionApi {
  private readonly http = inject(HttpClient);

  methods() {
    return this.http.get<unknown>('/auth/metodos').pipe(timeout(8000), map(value => {
      const {google, demonstracao} = object(value);
      if (typeof google !== 'boolean') throw new Error('Métodos de entrada inválidos.');
      return {google, demonstracao: demoPolicy(demonstracao)};
    }));
  }

  current() {
    return this.http.get<unknown>('/auth/sessao').pipe(timeout(8000), map(value => {
      const { id, usuario, csrf } = object(value);
      if (typeof id !== 'string' || !UUID.test(id) || typeof usuario !== 'string' || !usuario
          || typeof csrf !== 'string' || !csrf) throw new Error('Resposta de sessão inválida.');
      return { id, usuario, csrf };
    }), catchError(error => error instanceof HttpErrorResponse && error.status === 401
      ? of(null) : throwError(() => error)));
  }

  login(usuario: string, senha: string) {
    return this.http.get<unknown>('/auth/csrf').pipe(timeout(8000), switchMap(value => {
      const { token } = object(value);
      if (typeof token !== 'string' || !token) throw new Error('Token de sessão inválido.');
      const body = new URLSearchParams({ usuario, senha }).toString();
      return this.http.post<void>('/auth/login', body, { headers: {
        'Content-Type': 'application/x-www-form-urlencoded', 'X-CSRF-TOKEN': token
      }}).pipe(timeout(passwordHashTimeout));
    }), switchMap(() => this.current()), map(session => {
      if (session?.usuario !== usuario) throw new Error('Sessão diferente da conta informada.');
      return session;
    }));
  }

  register(email: string, senha: string) {
    return this.http.get<unknown>('/auth/csrf').pipe(timeout(8000), switchMap(value => {
      const {token} = object(value);
      if (typeof token !== 'string' || !token) throw new Error('Token de sessão inválido.');
      return this.http.post<void>('/auth/registro', {email, senha}, {
        headers: {'X-CSRF-TOKEN': token}
      }).pipe(timeout(passwordHashTimeout));
    }));
  }

  logout(session: AccountSession) {
    return this.http.post<void>('/auth/logout', '', { headers: { 'X-CSRF-TOKEN': session.csrf } })
      .pipe(timeout(8000));
  }
}
