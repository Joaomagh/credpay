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
const path='/cobrancas/'+bill.id+'/recebimento';
const date='2026-11-03';
const response=JSON.stringify({...bill,valor:'VALOR_EXATO',situacao:'PAGA',recebimento:{
  dataRecebimento:date,registradoEm:'2026-11-04T12:00:00.123456Z',origem:'MANUAL'}})
  .replace('"VALOR_EXATO"','12345678901234567.89');

describe('Registro HTTP de recebimento manual',()=>{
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

  it('envia somente data com conta/CSRF e confirma recebimento integral exato',()=>{
    let result: BillDetail|undefined;
    api.registerReceipt(bill,date,account).subscribe({next:value=>result=value,error:()=>{}});
    const request=http.expectOne(path);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toBe('{"dataRecebimento":"2026-11-03"}');
    expect(request.request.headers.get('X-CredPay-Conta')).toBe(account.id);
    expect(request.request.headers.get('X-CSRF-TOKEN')).toBe(account.csrf);
    expect(request.request.headers.has('Idempotency-Key')).toBe(false);
    request.flush(response);
    expect(result?.situacao).toBe('PAGA');
    expect(result?.valor).toBe(bill.valor);
    expect(result?.recebimento?.dataRecebimento).toBe(date);
  });

  it('recusa sessão ausente antes da escrita',()=>{
    let error: unknown;
    api.registerReceipt(bill,date,null).subscribe({error:value=>error=value});
    expect(error).toBeInstanceOf(HttpErrorResponse);
    expect((error as HttpErrorResponse).status).toBe(401);
    http.expectNone(path);
  });

  it.each(['2026-02-30','2026-11-03T00:00:00Z'])('recusa data inválida antes do POST: %s',invalid=>{
    let rejected=false;
    api.registerReceipt(bill,invalid,account).subscribe({error:()=>rejected=true});
    expect(rejected).toBe(true); http.expectNone(path);
  });

  it.each([
    response.replace(bill.id,account.id),response.replace(bill.valor,'12345678901234567.88'),
    response.replace('"dataRecebimento":"2026-11-03"','"dataRecebimento":"2026-11-02"'),
    response.replace('"MANUAL"','"BANCO"'),response.replace('"PAGA"','"ABERTA"'),
    response.replace('"valor":12345678901234567.89','"valor":"12345678901234567.89"')
  ])('recusa confirmação divergente ou fora do contrato',body=>{
    let rejected=false;
    api.registerReceipt(bill,date,account).subscribe({next:()=>{throw new Error('Confirmação inválida aceita');},error:()=>rejected=true});
    http.expectOne(path).flush(body);
    expect(rejected).toBe(true);
  });

  it('compara a resposta com a cobrança original mesmo se o chamador alterar o objeto',()=>{
    const draft={...bill};
    let result: BillDetail|undefined;
    api.registerReceipt(draft,date,account).subscribe({next:value=>result=value,error:()=>{}});
    draft.valor='1.00';
    http.expectOne(path).flush(response);
    expect(result?.valor).toBe(bill.valor);
  });

  it('descarta resposta anterior sem invalidar nova geração de sessão',()=>{
    let rejected=false;
    api.registerReceipt(bill,date,account).subscribe({error:()=>rejected=true});
    const request=http.expectOne(path);
    const next={...account,csrf:'csrf-novo'};
    context.confirm(next); request.flush(response);
    expect(rejected).toBe(true);
    expect(context.session()).toEqual(next);
  });

  it.each([401,403])('recusa autorização %s e encerra somente sessão atual',status=>{
    api.registerReceipt(bill,date,account).subscribe({error:()=>{}});
    http.expectOne(path).flush(null,{status,statusText:'Unauthorized'});
    expect(context.session()).toBeNull();
  });

  it.each([409,422,429])('preserva sessão e não reenvia automaticamente no erro %s',status=>{
    api.registerReceipt(bill,date,account).subscribe({error:()=>{}});
    http.expectOne(path).flush(null,{status,statusText:'Rejected'});
    expect(context.session()).toEqual(account);
    http.expectNone(path);
  });
});
