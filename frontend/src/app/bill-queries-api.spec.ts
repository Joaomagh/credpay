import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AUTH_REQUIRED } from './auth-mode';
import { BillDetail, BillPage, BillSummary } from './bill-query';
import { BillQueriesApi } from './bill-queries-api';
import { SessionContext } from './session-context';

const account = {id:'11111111-1111-4111-8111-111111111111',usuario:'conta-ensaio',csrf:'csrf-ensaio'};
const id = '44444444-4444-4444-8444-444444444444';
const body = '{"id":"' + id + '","clienteId":"22222222-2222-4222-8222-222222222222",'
  + '"clienteNome":"Cliente de ensaio","descricao":"Serviço mensal","valor":12345678901234567.89,'
  + '"moeda":"BRL","vencimento":"2026-11-28","criadaEm":"2026-11-28T12:00:00.123456Z",'
  + '"situacao":"VENCIDA","recebimento":null}';
const summaryBody = '{"emAberto":{"quantidade":3,"valor":12345678901234567.89},'
  + '"vencidas":{"quantidade":1,"valor":100.00},"recebidoNoMes":{"quantidade":0,"valor":0.00}}';

describe('HTTP da consulta financeira', () => {
  let api: BillQueriesApi;
  let http: HttpTestingController;
  let context: SessionContext;
  beforeEach(() => {
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),
      {provide:AUTH_REQUIRED,useValue:true},
      {provide:Router,useValue:{url:'/',navigateByUrl:vi.fn().mockResolvedValue(true)}}]});
    api=TestBed.inject(BillQueriesApi);
    http=TestBed.inject(HttpTestingController);
    context=TestBed.inject(SessionContext);
    context.confirm(account);
  });
  afterEach(() => http.verify());

  it('consulta detalhe da conta preservando o decimal JSON exato', () => {
    let result: BillDetail | undefined;
    api.get(id,account).subscribe({next:value=>result=value,error:()=>{}});
    const request=http.expectOne('/cobrancas/' + id);
    expect(request.request.method).toBe('GET');
    expect(request.request.headers.get('X-CredPay-Conta')).toBe(account.id);
    request.flush(body);
    expect(result?.valor).toBe('12345678901234567.89');
    expect(result?.clienteNome).toBe('Cliente de ensaio');
  });

  it('lista com situação, limite e cursor da conta sem arredondar itens', () => {
    let result: BillPage | undefined;
    const after='33333333-3333-4333-8333-333333333333';
    api.list(account,'VENCIDA',after).subscribe({next:value=>result=value,error:()=>{}});
    const request=http.expectOne(r=>r.url==='/cobrancas');
    expect(request.request.params.get('situacao')).toBe('VENCIDA');
    expect(request.request.params.get('limite')).toBe('20');
    expect(request.request.params.get('apos')).toBe(after);
    expect(request.request.headers.get('X-CredPay-Conta')).toBe(account.id);
    request.flush('{"itens":[' + body + '],"proximo":null}');
    expect(result?.itens[0].valor).toBe('12345678901234567.89');
  });

  it('recusa sessão ausente antes de enviar lista ou detalhe', () => {
    const errors: unknown[]=[];
    api.get(id,null).subscribe({error:value=>errors.push(value)});
    api.list(null).subscribe({error:value=>errors.push(value)});
    expect(errors).toHaveLength(2);
    expect(errors.every(error=>error instanceof HttpErrorResponse && error.status===401)).toBe(true);
    http.expectNone(r=>r.url.startsWith('/cobrancas'));
  });

  it.each([body.replace(id,account.id),body.replace('"valor":12345678901234567.89','"valor":"12345678901234567.89"')])
  ('recusa detalhe de outro ID ou valor fora do contrato', response => {
    let rejected=false;
    api.get(id,account).subscribe({next:()=>{throw new Error('Resposta inválida aceita');},error:()=>rejected=true});
    http.expectOne('/cobrancas/' + id).flush(response);
    expect(rejected).toBe(true);
  });

  it('descarta resposta antiga mesmo após reentrada na mesma conta', () => {
    let rejected=false;
    api.list(account).subscribe({next:()=>{throw new Error('Resposta antiga aceita');},error:()=>rejected=true});
    const request=http.expectOne(r=>r.url==='/cobrancas');
    const next={...account,csrf:'csrf-novo'};
    context.confirm(next);
    request.flush('{"itens":[' + body + '],"proximo":null}');
    expect(rejected).toBe(true);
    expect(context.session()).toEqual(next);
  });

  it('401 atual encerra sessão; 401 antigo preserva nova geração', () => {
    api.get(id,account).subscribe({error:()=>{}});
    const old=http.expectOne('/cobrancas/' + id);
    const next={...account,csrf:'csrf-novo'};
    context.confirm(next);
    old.flush(null,{status:401,statusText:'Unauthorized'});
    expect(context.session()).toEqual(next);
    api.list(next).subscribe({error:()=>{}});
    http.expectOne(r=>r.url==='/cobrancas').flush(null,{status:401,statusText:'Unauthorized'});
    expect(context.session()).toBeNull();
  });

  it('consulta resumo da conta preservando os decimais exatos', () => {
    let result: BillSummary | undefined;
    api.summary(account).subscribe({next:value=>result=value,error:()=>{}});
    const request=http.expectOne('/cobrancas/resumo');
    expect(request.request.method).toBe('GET');
    expect(request.request.headers.get('X-CredPay-Conta')).toBe(account.id);
    request.flush(summaryBody);
    expect(result).toEqual({emAberto:{quantidade:3,valor:'12345678901234567.89'},
      vencidas:{quantidade:1,valor:'100.00'},recebidoNoMes:{quantidade:0,valor:'0.00'}});
  });

  it.each([summaryBody.replace('"valor":100.00','"valor":"100.00"'),summaryBody.replace('"quantidade":1','"quantidade":-1'),
    summaryBody.replace('"valor":100.00','"valor":100.5'),summaryBody.replace(',"recebidoNoMes":{"quantidade":0,"valor":0.00}','')])
  ('recusa resumo fora do contrato %s', response => {
    let rejected=false;
    api.summary(account).subscribe({next:()=>{throw new Error('Resumo inválido aceito');},error:()=>rejected=true});
    http.expectOne('/cobrancas/resumo').flush(response);
    expect(rejected).toBe(true);
  });

  it('recusa resumo sem sessão antes de enviar', () => {
    let status=0;
    api.summary(null).subscribe({error:value=>status=value.status});
    expect(status).toBe(401);
    http.expectNone('/cobrancas/resumo');
  });

  const cancelled=body.replace('"VENCIDA"','"CANCELADA"')
    .replace('"recebimento":null','"recebimento":null,"cancelamento":{"canceladaEm":"2026-11-27T19:00:00.987654Z"}');

  it('lista canceladas com o instante do cancelamento', () => {
    let result: BillPage | undefined;
    api.list(account,'CANCELADA').subscribe({next:value=>result=value,error:()=>{}});
    const request=http.expectOne(r=>r.url==='/cobrancas');
    expect(request.request.params.get('situacao')).toBe('CANCELADA');
    request.flush('{"itens":[' + cancelled + '],"proximo":null}');
    expect(result?.itens[0].situacao).toBe('CANCELADA');
    expect(result?.itens[0].cancelamento).toEqual({canceladaEm:'2026-11-27T19:00:00.987654Z'});
  });

  it('detalhe sem cancelamento continua válido quando o campo não vem', () => {
    let result: BillDetail | undefined;
    api.get(id,account).subscribe({next:value=>result=value,error:()=>{}});
    http.expectOne('/cobrancas/' + id).flush(body);
    expect(result?.cancelamento).toBeNull();
  });

  it.each([
    ['ABERTA', cancelled],
    ['CANCELADA', body],
    ['CANCELADA', cancelled.replace(',"cancelamento":{"canceladaEm":"2026-11-27T19:00:00.987654Z"}','')],
    ['VENCIDA', body.replace('"recebimento":null','"recebimento":null,"cancelamento":{"canceladaEm":"2026-11-27T19:00:00Z"}')]
  ] as const)('recusa item fora do filtro %s ou cancelamento incoerente', (status, item) => {
    let rejected=false;
    api.list(account,status).subscribe({next:()=>{throw new Error('Lista inválida aceita');},error:()=>rejected=true});
    http.expectOne(r=>r.url==='/cobrancas').flush('{"itens":[' + item + '],"proximo":null}');
    expect(rejected).toBe(true);
  });
});
