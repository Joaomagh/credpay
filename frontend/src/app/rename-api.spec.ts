import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AUTH_REQUIRED } from './auth-mode';
import { ClientsApi } from './clients-api';
import { Client } from './client';
import { SessionContext } from './session-context';

const contaA = {id: '11111111-1111-4111-8111-111111111111', usuario: 'conta-a', csrf: 'csrf-a'};
const id = '33333333-3333-4333-8333-333333333333';
const caminho = '/clientes/' + id + '/alteracao';

describe('Contrato HTTP da alteração de nome do cliente', () => {
  let api: ClientsApi;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({providers: [provideHttpClient(), provideHttpClientTesting(),
      {provide: AUTH_REQUIRED, useValue: true},
      {provide: Router, useValue: {url: '/', navigateByUrl: vi.fn().mockResolvedValue(true)}}]});
    api = TestBed.inject(ClientsApi);
    http = TestBed.inject(HttpTestingController);
    TestBed.inject(SessionContext).confirm(contaA);
  });
  afterEach(() => http.verify());

  it('envia somente o nome normalizado, com conta e CSRF, e devolve o cliente alterado', () => {
    let recebido: Client | undefined;
    api.rename(id, '  Ana Souza ', contaA).subscribe(value => recebido = value);
    const pedido = http.expectOne(caminho);
    expect(pedido.request.method).toBe('POST');
    expect(pedido.request.body).toEqual({nome: 'Ana Souza'});
    expect(pedido.request.headers.get('X-CredPay-Conta')).toBe(contaA.id);
    expect(pedido.request.headers.get('X-CSRF-TOKEN')).toBe(contaA.csrf);
    pedido.flush({id, nome: 'Ana Souza'});
    expect(recebido).toEqual({id, nome: 'Ana Souza'});
  });

  it('recusa resposta de outro cliente ou com nome diferente do enviado', () => {
    const erros: Error[] = [];
    api.rename(id, 'Ana Souza', contaA).subscribe({error: error => erros.push(error)});
    http.expectOne(caminho).flush({id: '44444444-4444-4444-8444-444444444444', nome: 'Ana Souza'});
    api.rename(id, 'Ana Souza', contaA).subscribe({error: error => erros.push(error)});
    http.expectOne(caminho).flush({id, nome: 'Outro'});
    expect(erros).toHaveLength(2);
  });

  it('não envia nome inválido nem identificador fora do formato', () => {
    const erros: unknown[] = [];
    api.rename(id, ' ', contaA).subscribe({error: error => erros.push(error)});
    api.rename('nao-uuid', 'Ana', contaA).subscribe({error: error => erros.push(error)});
    http.expectNone(() => true);
    expect(erros).toHaveLength(2);
  });

  it('propaga 404 sem trocar o nome localmente', () => {
    let erro: HttpErrorResponse | undefined;
    api.rename(id, 'Ana', contaA).subscribe({error: error => erro = error});
    http.expectOne(caminho).flush({detail: 'cliente não encontrado'}, {status: 404, statusText: 'Not Found'});
    expect(erro?.status).toBe(404);
  });
});
