import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AUTH_REQUIRED } from './auth-mode';
import { Bill, BillIntent } from './bill';
import { BillsApi } from './bills-api';
import { SessionContext } from './session-context';

const account = {id:'11111111-1111-4111-8111-111111111111', usuario:'conta-ensaio', csrf:'csrf-ensaio'};
const draft = {clienteId:'22222222-2222-4222-8222-222222222222', descricao:'Serviço mensal',
  valor:'12345678901234567.89', moeda:'BRL' as const, vencimento:'2026-11-28'};
const intent: BillIntent = {key:'33333333-3333-4333-8333-333333333333', pedido:draft};
const receipt = '{"id":"44444444-4444-4444-8444-444444444444","clienteId":"22222222-2222-4222-8222-222222222222",'
  + '"descricao":"Serviço mensal","valor":12345678901234567.89,"moeda":"BRL","vencimento":"2026-11-28","criadaEm":"2026-11-28T12:00:00.123456Z"}';

describe('Contrato HTTP de cobranças', () => {
  let api: BillsApi;
  let http: HttpTestingController;
  let context: SessionContext;
  beforeEach(() => {
    TestBed.configureTestingModule({providers:[provideHttpClient(), provideHttpClientTesting(),
      {provide:AUTH_REQUIRED,useValue:true},
      {provide:Router,useValue:{url:'/',navigateByUrl:vi.fn().mockResolvedValue(true)}}]});
    api = TestBed.inject(BillsApi);
    http = TestBed.inject(HttpTestingController);
    context = TestBed.inject(SessionContext);
    context.confirm(account);
  });
  afterEach(() => http.verify());

  it('envia decimal exato, chave, conta e CSRF e confirma o mesmo pedido', () => {
    let received: Bill | undefined;
    api.create(intent, account).subscribe({next:value => received=value, error:()=>{}});
    const request = http.expectOne('/cobrancas');
    expect(request.request.method).toBe('POST');
    expect(request.request.headers.get('X-CredPay-Conta')).toBe(account.id);
    expect(request.request.headers.get('X-CSRF-TOKEN')).toBe(account.csrf);
    expect(request.request.headers.get('Idempotency-Key')).toBe(intent.key);
    expect(request.request.body).toContain('"valor":12345678901234567.89');
    expect(request.request.body).not.toContain('contaId');
    request.flush(receipt, {status:201,statusText:'Created'});
    expect(received?.valor).toBe(draft.valor);
    expect(received?.clienteId).toBe(draft.clienteId);
    expect(received?.criadaEm).toBe('2026-11-28T12:00:00.123456Z');
  });

  it('recusa sessão ausente antes do envio', () => {
    let error: unknown;
    api.create(intent,null).subscribe({error:value=>error=value});
    expect(error).toBeInstanceOf(HttpErrorResponse);
    expect((error as HttpErrorResponse).status).toBe(401);
    http.expectNone('/cobrancas');
  });

  it.each([
    receipt.replace('Serviço mensal','Outro serviço'),
    receipt.replace('12345678901234567.89','12345678901234567.88'),
    receipt.replace('"valor":12345678901234567.89','"valor":"12345678901234567.89"'),
    receipt.replace('2026-11-28T12:00:00.123456Z','invalido')
  ])('não confirma recibo divergente ou malformado', response => {
    let rejected=false;
    let received=false;
    api.create(intent,account).subscribe({next:()=>received=true,error:()=>rejected=true});
    http.expectOne('/cobrancas').flush(response, {status:201,statusText:'Created'});
    expect(rejected).toBe(true);
    expect(received).toBe(false);
  });

  it('descarta recibo de sessão anterior mesmo em novo login da mesma conta', () => {
    let received=false;
    let rejected=false;
    api.create(intent,account).subscribe({next:()=>received=true,error:()=>rejected=true});
    const request=http.expectOne('/cobrancas');
    const next={...account,csrf:'csrf-novo'};
    context.confirm(next);
    request.flush(receipt, {status:201,statusText:'Created'});
    expect(received).toBe(false);
    expect(rejected).toBe(true);
    expect(context.session()).toEqual(next);
  });

  it.each([401,403])('invalida sessão atual na recusa %s, sem reenviar automaticamente', status => {
    api.create(intent,account).subscribe({error:()=>{}});
    http.expectOne('/cobrancas').flush(null,{status,statusText:'Unauthorized'});
    expect(context.session()).toBeNull();
    http.expectNone('/cobrancas');
  });
});
