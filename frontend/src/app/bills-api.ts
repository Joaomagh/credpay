import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, defer, map, tap, throwError, timeout } from 'rxjs';
import { LosslessNumber, isLosslessNumber, parse, stringify } from 'lossless-json';
import { Bill, BillIntent, billDraft, billReceipt } from './bill';
import { AccountSession } from './session-api';
import { SessionContext } from './session-context';
import { UUID } from './transaction';

@Injectable({providedIn: 'root'})
export class BillsApi {
  private readonly http = inject(HttpClient);
  private readonly context = inject(SessionContext);

  create(intent: BillIntent, account: AccountSession | null): Observable<Bill> {
    const snapshot = {key:intent.key, pedido:{...intent.pedido}};
    const revision = this.context.revision;
    const allowed = () => this.context.required && account !== null
      && this.context.matches(account) && this.context.revision === revision;
    return defer(() => {
      if (!allowed() || account === null) return throwError(() => this.expired());
      if (!UUID.test(snapshot.key)) return throwError(() => new Error('Pedido de cobrança inválido.'));
      const draft = billDraft(snapshot.pedido);
      const body = stringify({...draft,valor:new LosslessNumber(draft.valor)});
      return this.http.post('/cobrancas',body,{responseType:'text',headers:{
        'Content-Type':'application/json', 'Idempotency-Key':snapshot.key,
        'X-CredPay-Conta':account.id, 'X-CSRF-TOKEN':account.csrf
      }}).pipe(timeout(8000),map(text => {
        if (!allowed()) throw this.expired();
        const data = parse(text) as Record<string,unknown> | null;
        if (!data || !isLosslessNumber(data['valor'])) throw new Error('Resposta da cobrança fora do contrato.');
        return billReceipt({...data,valor:data['valor'].value},draft);
      }),tap({error:error => {
        if (allowed() && error instanceof HttpErrorResponse && (error.status === 401 || error.status === 403)) {
          this.context.invalidate();
        }
      }}));
    });
  }

  private expired(): HttpErrorResponse { return new HttpErrorResponse({status:401,statusText:'Unauthorized'}); }
}
