import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, defer, map, of, tap, throwError, timeout } from 'rxjs';
import { AccountSession } from './session-api';
import { SessionContext } from './session-context';

export interface KeySummary { prefixo: string; criadaEm: string; }
export interface NewKey { chave: string; prefixo: string; }
export interface WebhookSummary { url: string; atualizadoEm: string; }
export interface ConfiguredWebhook extends WebhookSummary { segredo: string; }

const KEY = /^cp_test_[A-Za-z0-9_-]{43}$/;
const PREFIX = /^cp_test_[A-Za-z0-9_-]{4}$/;
const SECRET = /^whsec_[A-Za-z0-9_-]{43}$/;
const INSTANT = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?Z$/;

function fora(): never { throw new Error('Resposta de integrações fora do contrato.'); }

function https(url: unknown): string {
  if (typeof url !== 'string' || url.length > 2048 || !url.startsWith('https://')) fora();
  return url;
}

function keySummary(value: unknown): KeySummary {
  const data = value as Partial<KeySummary> | null;
  if (!data || typeof data.prefixo !== 'string' || !PREFIX.test(data.prefixo)
      || typeof data.criadaEm !== 'string' || !INSTANT.test(data.criadaEm)) fora();
  return {prefixo: data.prefixo, criadaEm: data.criadaEm};
}

function newKey(value: unknown): NewKey {
  const data = value as Partial<NewKey> | null;
  if (!data || typeof data.chave !== 'string' || !KEY.test(data.chave) || data.prefixo !== data.chave.slice(0, 12)) fora();
  return {chave: data.chave, prefixo: data.prefixo};
}

function webhookSummary(value: unknown): WebhookSummary {
  const data = value as Partial<WebhookSummary> | null;
  if (!data || typeof data.atualizadoEm !== 'string' || !INSTANT.test(data.atualizadoEm)) fora();
  return {url: https(data.url), atualizadoEm: data.atualizadoEm};
}

function configuredWebhook(value: unknown): ConfiguredWebhook {
  const data = value as Partial<ConfiguredWebhook> | null;
  if (!data || typeof data.segredo !== 'string' || !SECRET.test(data.segredo)) fora();
  return {...webhookSummary(data), segredo: data.segredo};
}

/** Chave e segredo só existem na resposta da geração: nada aqui grava em storage. */
@Injectable({providedIn: 'root'})
export class IntegrationsApi {
  private readonly http = inject(HttpClient);
  private readonly context = inject(SessionContext);

  key(account: AccountSession | null): Observable<KeySummary | null> {
    return this.query('/conta/chaves-api', account, keySummary);
  }

  webhook(account: AccountSession | null): Observable<WebhookSummary | null> {
    return this.query('/conta/webhook', account, webhookSummary);
  }

  generateKey(account: AccountSession | null): Observable<NewKey> {
    return this.write('/conta/chaves-api', {}, account, newKey);
  }

  configureWebhook(url: string, account: AccountSession | null): Observable<ConfiguredWebhook> {
    return this.write('/conta/webhook', {url}, account, value => {
      const result = configuredWebhook(value);
      if (result.url !== url) fora();
      return result;
    });
  }

  private query<T>(path: string, account: AccountSession | null, decode: (value: unknown) => T): Observable<T | null> {
    return defer(() => {
      if (!this.allowed(account)) return throwError(() => this.expired());
      return this.read(this.http.get<unknown>(path), account, decode, false).pipe(catchError(error =>
        error instanceof HttpErrorResponse && error.status === 404 ? of(null) : throwError(() => error)));
    });
  }

  private write<T>(path: string, body: object, account: AccountSession | null,
                   decode: (value: unknown) => T): Observable<T> {
    return defer(() => {
      if (!this.allowed(account)) return throwError(() => this.expired());
      return this.read(this.http.post<unknown>(path, body, {headers: {
        'Content-Type': 'application/json', 'X-CSRF-TOKEN': account.csrf
      }}), account, decode, true);
    });
  }

  private allowed(account: AccountSession | null): account is AccountSession {
    return this.context.required && account !== null && this.context.matches(account);
  }

  private expired(): HttpErrorResponse { return new HttpErrorResponse({status: 401, statusText: 'Unauthorized'}); }

  private read<T>(source: Observable<unknown>, account: AccountSession, decode: (value: unknown) => T,
                  write: boolean): Observable<T> {
    const revision = this.context.revision;
    return source.pipe(timeout(8000), map(value => {
      if (!this.allowed(account) || this.context.revision !== revision) throw this.expired();
      return decode(value);
    }), tap({error: error => {
      if (this.context.revision === revision && this.allowed(account) && error instanceof HttpErrorResponse
          && (error.status === 401 || (write && error.status === 403))) this.context.invalidate();
    }}));
  }
}
