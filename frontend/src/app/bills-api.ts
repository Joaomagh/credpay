import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, defer, map, tap, throwError, timeout } from 'rxjs';
import { LosslessNumber, isLosslessNumber, parse, stringify } from 'lossless-json';
import { Bill, BillIntent, billDate, billDraft, billReceipt } from './bill';
import { AccountSession } from './session-api';
import { SessionContext } from './session-context';
import { UUID } from './transaction';
import { BillDetail, billDetail } from './bill-query';

/** Texto digitado na tela; o cliente não faz parte da alteração. */
export interface BillChanges { descricao: string; valor: string; vencimento: string }

@Injectable({providedIn: 'root'})
export class BillsApi {
  private readonly http = inject(HttpClient);
  private readonly context = inject(SessionContext);

  registerReceipt(bill: BillDetail, date: string, account: AccountSession | null): Observable<BillDetail> {
    const snapshot={...bill};
    const revision=this.context.revision;
    const allowed=()=>this.context.required && account!==null
      && this.context.matches(account) && this.context.revision===revision;
    return defer(()=>{
      if (!allowed() || account===null) return throwError(()=>this.expired());
      if (!UUID.test(snapshot.id)) throw new Error('Cobrança inválida.');
      const draft=billDraft(snapshot);
      const selected=billDate(date);
      return this.http.post('/cobrancas/'+encodeURIComponent(snapshot.id)+'/recebimento',
        JSON.stringify({dataRecebimento:selected}),{responseType:'text',headers:{
          'Content-Type':'application/json','X-CredPay-Conta':account.id,'X-CSRF-TOKEN':account.csrf
        }}).pipe(timeout(8000),map(text=>{
        if (!allowed()) throw this.expired();
        const current=billDetail(this.moneyResponse(text));
        billReceipt(current,draft);
        if (current.id!==snapshot.id.toLowerCase() || current.situacao!=='PAGA'
            || current.recebimento?.dataRecebimento!==selected) {
          throw new Error('Não foi possível confirmar o recebimento solicitado.');
        }
        return current;
      }),tap({error:error=>{
        if (allowed() && error instanceof HttpErrorResponse && (error.status===401 || error.status===403)) {
          this.context.invalidate();
        }
      }}));
    });
  }

  update(bill: BillDetail, changes: BillChanges, account: AccountSession | null): Observable<BillDetail> {
    const snapshot={...bill};
    const typed={...changes};
    const revision=this.context.revision;
    const allowed=()=>this.context.required && account!==null
      && this.context.matches(account) && this.context.revision===revision;
    return defer(()=>{
      if (!allowed() || account===null) return throwError(()=>this.expired());
      if (!UUID.test(snapshot.id)) throw new Error('Cobrança inválida.');
      // O cliente vem da cobrança atual; a tela só escolhe descrição, valor e vencimento.
      const draft=billDraft({...snapshot,descricao:typed.descricao,valor:typed.valor,vencimento:typed.vencimento});
      const body=stringify({descricao:draft.descricao,valor:new LosslessNumber(draft.valor),vencimento:draft.vencimento});
      return this.http.post('/cobrancas/'+encodeURIComponent(snapshot.id)+'/alteracao',body,{responseType:'text',headers:{
        'Content-Type':'application/json','X-CredPay-Conta':account.id,'X-CSRF-TOKEN':account.csrf
      }}).pipe(timeout(8000),map(text=>{
        if (!allowed()) throw this.expired();
        const current=billDetail(this.moneyResponse(text));
        billReceipt(current,draft);
        if (current.id!==snapshot.id.toLowerCase() || (current.situacao!=='ABERTA' && current.situacao!=='VENCIDA')) {
          throw new Error('Não foi possível confirmar a alteração solicitada.');
        }
        return current;
      }),tap({error:error=>{
        if (allowed() && error instanceof HttpErrorResponse && (error.status===401 || error.status===403)) {
          this.context.invalidate();
        }
      }}));
    });
  }

  cancel(bill: BillDetail, account: AccountSession | null): Observable<BillDetail> {
    const snapshot={...bill};
    const revision=this.context.revision;
    const allowed=()=>this.context.required && account!==null
      && this.context.matches(account) && this.context.revision===revision;
    return defer(()=>{
      if (!allowed() || account===null) return throwError(()=>this.expired());
      if (!UUID.test(snapshot.id)) throw new Error('Cobrança inválida.');
      const draft=billDraft(snapshot);
      return this.http.post('/cobrancas/'+encodeURIComponent(snapshot.id)+'/cancelamento','{}',{responseType:'text',headers:{
        'Content-Type':'application/json','X-CredPay-Conta':account.id,'X-CSRF-TOKEN':account.csrf
      }}).pipe(timeout(8000),map(text=>{
        if (!allowed()) throw this.expired();
        const current=billDetail(this.moneyResponse(text));
        billReceipt(current,draft);
        if (current.id!==snapshot.id.toLowerCase() || current.situacao!=='CANCELADA') {
          throw new Error('Não foi possível confirmar o cancelamento solicitado.');
        }
        return current;
      }),tap({error:error=>{
        if (allowed() && error instanceof HttpErrorResponse && (error.status===401 || error.status===403)) {
          this.context.invalidate();
        }
      }}));
    });
  }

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
        return billReceipt(this.moneyResponse(text),draft);
      }),tap({error:error => {
        if (allowed() && error instanceof HttpErrorResponse && (error.status === 401 || error.status === 403)) {
          this.context.invalidate();
        }
      }}));
    });
  }

  private moneyResponse(text: string): Record<string,unknown> {
    const data=parse(text) as Record<string,unknown> | null;
    if (!data || !isLosslessNumber(data['valor'])) throw new Error('Resposta da cobrança fora do contrato.');
    return {...data,valor:data['valor'].value};
  }

  private expired(): HttpErrorResponse { return new HttpErrorResponse({status:401,statusText:'Unauthorized'}); }
}
