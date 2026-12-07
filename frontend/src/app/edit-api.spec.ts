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

describe('Alteração HTTP de cobrança',()=>{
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

  const editPath='/cobrancas/'+bill.id+'/alteracao';
  const changes={descricao:' Serviço trimestral ',valor:'1.500,50',vencimento:'2026-12-20'};
  function edited(overrides: Record<string,unknown>={}): string {
    return JSON.stringify({...bill,descricao:'Serviço trimestral',valor:'VALOR_EXATO',vencimento:'2026-12-20',
      situacao:'ABERTA',alteradaEm:'2026-11-27T19:00:00.987654Z',...overrides}).replace('"VALOR_EXATO"','1500.50');
  }

  it('envia só descrição, valor exato e vencimento e confirma a alteração',()=>{
    let result: BillDetail|undefined;
    api.update(bill,changes,account).subscribe({next:value=>result=value,error:()=>{}});
    const request=http.expectOne(editPath);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toBe('{"descricao":"Serviço trimestral","valor":1500.50,"vencimento":"2026-12-20"}');
    expect(request.request.headers.get('X-CredPay-Conta')).toBe(account.id);
    expect(request.request.headers.get('X-CSRF-TOKEN')).toBe(account.csrf);
    request.flush(edited());
    expect(result?.valor).toBe('1500.50');
    expect(result?.clienteId).toBe(bill.clienteId);
    expect(result?.alteradaEm).toBe('2026-11-27T19:00:00.987654Z');
  });

  it('não envia valor ambíguo ou descrição vazia',()=>{
    const errors: string[]=[];
    api.update(bill,{...changes,valor:'1.500'},account).subscribe({error:error=>errors.push(error.message)});
    api.update(bill,{...changes,descricao:'  '},account).subscribe({error:error=>errors.push(error.message)});
    expect(errors).toEqual(['Use vírgula para os centavos. Exemplo: 1.500,00.','Informe a descrição, com até 240 caracteres.']);
    http.expectNone(editPath);
  });

  it.each([{valor:'VALOR_ERRADO'},{clienteId:'33333333-3333-4333-8333-333333333333'},{descricao:'Outra'},
    {situacao:'PAGA'},{alteradaEm:'ontem'}])('recusa resposta que não confirma a alteração %#',overrides=>{
    let rejected=false;
    api.update(bill,changes,account).subscribe({next:()=>{throw new Error('Resposta inválida aceita');},error:()=>rejected=true});
    http.expectOne(editPath).flush(edited(overrides).replace('"VALOR_ERRADO"','1500.51'));
    expect(rejected).toBe(true);
  });
});
