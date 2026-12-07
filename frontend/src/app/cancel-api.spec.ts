import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AUTH_REQUIRED } from './auth-mode';
import { BillsApi } from './bills-api';
import { BillDetail } from './bill-query';
import { SessionContext } from './session-context';

const account={id:'11111111-1111-4111-8111-111111111111',usuario:'conta-ensaio',csrf:'csrf-ensaio'};
const bill: BillDetail={id:'44444444-4444-4444-8444-444444444444',clienteId:'22222222-2222-4222-8222-222222222222',
  clienteNome:'Cliente Exemplo',descricao:'Serviço mensal',valor:'12345678901234567.89',moeda:'BRL',
  vencimento:'2026-11-28',criadaEm:'2026-11-02T12:00:00Z',situacao:'VENCIDA',recebimento:null,cancelamento:null,alteradaEm:null};
const path='/cobrancas/'+bill.id+'/cancelamento';
function response(changes: Record<string,unknown>={}): string {
  return JSON.stringify({...bill,valor:'VALOR_EXATO',situacao:'CANCELADA',
    cancelamento:{canceladaEm:'2026-11-27T19:00:00.987654Z'},...changes})
    .replace('"VALOR_EXATO"','12345678901234567.89');
}

describe('Cancelamento HTTP de cobrança',()=>{
  let api: BillsApi;
  let http: HttpTestingController;
  let context: SessionContext;
  beforeEach(()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),
      {provide:AUTH_REQUIRED,useValue:true},
      {provide:Router,useValue:{url:'/',navigateByUrl:vi.fn().mockResolvedValue(true)}}]});
    api=TestBed.inject(BillsApi); http=TestBed.inject(HttpTestingController); context=TestBed.inject(SessionContext);
    context.confirm(account);
  });
  afterEach(()=>http.verify());

  it('envia objeto vazio com conta e CSRF e confirma a mesma cobrança cancelada',()=>{
    let result: BillDetail|undefined;
    api.cancel(bill,account).subscribe({next:value=>result=value,error:()=>{}});
    const request=http.expectOne(path);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toBe('{}');
    expect(request.request.headers.get('Content-Type')).toBe('application/json');
    expect(request.request.headers.get('X-CredPay-Conta')).toBe(account.id);
    expect(request.request.headers.get('X-CSRF-TOKEN')).toBe(account.csrf);
    request.flush(response());
    expect(result?.situacao).toBe('CANCELADA');
    expect(result?.valor).toBe(bill.valor);
    expect(result?.cancelamento).toEqual({canceladaEm:'2026-11-27T19:00:00.987654Z'});
  });

  it.each([{situacao:'VENCIDA',cancelamento:null},{descricao:'Outra descrição'},{cancelamento:null},
    {cancelamento:{canceladaEm:'ontem'}},{recebimento:{dataRecebimento:'2026-11-03',registradoEm:'2026-11-04T12:00:00Z',origem:'MANUAL'}}])
  ('recusa resposta que não confirma o cancelamento pedido %#',changes=>{
    let rejected=false;
    api.cancel(bill,account).subscribe({next:()=>{throw new Error('Resposta inválida aceita');},error:()=>rejected=true});
    http.expectOne(path).flush(response(changes));
    expect(rejected).toBe(true);
  });

  it('não envia sem sessão e 401 encerra a sessão atual',()=>{
    let status=0;
    api.cancel(bill,null).subscribe({error:error=>status=error.status});
    expect(status).toBe(401);
    http.expectNone(path);
    api.cancel(bill,account).subscribe({error:()=>{}});
    http.expectOne(path).flush(null,{status:401,statusText:'Unauthorized'});
    expect(context.session()).toBeNull();
    expect(new HttpErrorResponse({status:401})).toBeTruthy();
  });
});
