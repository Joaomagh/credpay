import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable, defer, map, tap, throwError, timeout } from 'rxjs';
import { isLosslessNumber, parse } from 'lossless-json';
import { BillDetail, BillPage, BillStatus, BillSummary, BillTotal, billDetail, billPage } from './bill-query';
import { AccountSession } from './session-api';
import { SessionContext } from './session-context';
import { UUID } from './transaction';

function detail(value: unknown): BillDetail {
  const data = value as Record<string,unknown> | null;
  if (!data || !isLosslessNumber(data['valor'])) throw new Error('Valor da cobrança fora do contrato.');
  return billDetail({...data,valor:data['valor'].value});
}

/** Quantidade vira number (é contagem); o valor fica em texto decimal exato, sempre com 2 casas. */
function total(value: unknown): BillTotal {
  const data = value as Record<string,unknown> | null;
  if (!data || !isLosslessNumber(data['quantidade']) || !isLosslessNumber(data['valor'])
      || !/^(?:0|[1-9]\d{0,8})$/.test(data['quantidade'].value) || !/^(?:0|[1-9]\d*)\.\d{2}$/.test(data['valor'].value)) {
    throw summaryError();
  }
  return {quantidade:Number(data['quantidade'].value),valor:data['valor'].value};
}

function summaryError(): Error { return new Error('Resumo das cobranças fora do contrato.'); }

@Injectable({providedIn:'root'})
export class BillQueriesApi {
  private readonly http = inject(HttpClient);
  private readonly context = inject(SessionContext);

  get(id: string, account: AccountSession | null): Observable<BillDetail> {
    return this.read(account, session => {
      if (!UUID.test(id)) throw new Error('Cobrança não encontrada.');
      return this.http.get('/cobrancas/' + encodeURIComponent(id),{
        responseType:'text',headers:{'X-CredPay-Conta':session.id}
      });
    }, value => {
      const result=detail(value);
      if (result.id !== id.toLowerCase()) throw new Error('Resposta pertence a outra cobrança.');
      return result;
    });
  }

  list(account: AccountSession | null, status: BillStatus = 'ABERTA', after: string | null = null): Observable<BillPage> {
    return this.read(account, session => {
      if (!['ABERTA','VENCIDA','PAGA','CANCELADA'].includes(status) || (after !== null && !UUID.test(after))) {
        throw new Error('Filtros de cobrança inválidos.');
      }
      let params=new HttpParams().set('limite','20').set('situacao',status);
      if (after !== null) params=params.set('apos',after);
      return this.http.get('/cobrancas',{params,responseType:'text',headers:{'X-CredPay-Conta':session.id}});
    }, value => {
      const data=value as Record<string,unknown> | null;
      if (!data || !Array.isArray(data['itens']) || data['itens'].length > 20) {
        throw new Error('Lista de cobranças fora do contrato.');
      }
      return billPage({...data,itens:data['itens'].map(detail)},status,after);
    });
  }

  summary(account: AccountSession | null): Observable<BillSummary> {
    return this.read(account, session => this.http.get('/cobrancas/resumo',{
      responseType:'text',headers:{'X-CredPay-Conta':session.id}
    }), value => {
      const data=value as Record<string,unknown> | null;
      if (!data) throw summaryError();
      return {emAberto:total(data['emAberto']),vencidas:total(data['vencidas']),recebidoNoMes:total(data['recebidoNoMes'])};
    });
  }

  private read<T>(account: AccountSession | null, request: (session: AccountSession) => Observable<string>,
                  decode: (value: unknown) => T): Observable<T> {
    const revision=this.context.revision;
    const allowed=() => this.context.required && account !== null
      && this.context.matches(account) && revision===this.context.revision;
    return defer(() => {
      if (!allowed() || account===null) return throwError(() => this.expired());
      return request(account).pipe(timeout(8000),map(text => {
        if (!allowed()) throw this.expired();
        return decode(parse(text));
      }),tap({error:error => {
        if (allowed() && error instanceof HttpErrorResponse && error.status===401) this.context.invalidate();
      }}));
    });
  }

  private expired(): HttpErrorResponse { return new HttpErrorResponse({status:401,statusText:'Unauthorized'}); }
}
