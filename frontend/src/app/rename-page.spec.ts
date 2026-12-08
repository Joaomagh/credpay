import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AUTH_REQUIRED } from './auth-mode';
import { ClientsPage } from './clients-page';
import { SessionContext } from './session-context';

const contaA = {id: '11111111-1111-4111-8111-111111111111', usuario: 'conta-a', csrf: 'csrf-a'};
const cliente = {id: '33333333-3333-4333-8333-333333333333', nome: 'Cliente Exemplo'};
const caminho = '/clientes/' + cliente.id + '/alteracao';

describe('Alteração do nome na tela de clientes', () => {
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({imports: [ClientsPage], providers: [provideHttpClient(), provideHttpClientTesting(),
      {provide: AUTH_REQUIRED, useValue: true},
      {provide: Router, useValue: {url: '/cadastros/clientes', navigateByUrl: vi.fn().mockResolvedValue(true)}}]});
    http = TestBed.inject(HttpTestingController);
    TestBed.inject(SessionContext).confirm(contaA);
  });
  afterEach(() => http.verify());

  async function abrirCadastro(): Promise<ComponentFixture<ClientsPage>> {
    const fixture = TestBed.createComponent(ClientsPage);
    fixture.detectChanges();
    http.expectOne(request => request.url === '/clientes').flush({itens: [cliente], proximo: null});
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('[aria-label="Ver cadastro de Cliente Exemplo"]') as HTMLButtonElement).click();
    http.expectOne('/clientes/' + cliente.id).flush(cliente);
    fixture.detectChanges();
    return fixture;
  }

  function botao(fixture: ComponentFixture<ClientsPage>, texto: string): HTMLButtonElement | undefined {
    return [...fixture.nativeElement.querySelectorAll('button')]
      .find((item: HTMLButtonElement) => item.textContent?.trim() === texto);
  }

  async function digitar(fixture: ComponentFixture<ClientsPage>, nome: string) {
    await fixture.whenStable();
    fixture.detectChanges();
    const input = fixture.nativeElement.querySelector('#rename-name') as HTMLInputElement;
    expect(input).not.toBeNull();
    input.value = nome;
    input.dispatchEvent(new Event('input', {bubbles: true}));
    await fixture.whenStable();
  }

  it('abre o formulário com o nome atual, salva uma vez e mostra o novo nome no cadastro e na lista', async () => {
    const fixture = await abrirCadastro();
    botao(fixture, 'Editar nome')!.click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect((fixture.nativeElement.querySelector('#rename-name') as HTMLInputElement).value).toBe('Cliente Exemplo');
    await digitar(fixture, ' Ana Souza ');
    botao(fixture, 'Salvar nome')!.click();
    fixture.detectChanges();
    expect(botao(fixture, 'Salvando…')?.disabled).toBe(true);
    const pedido = http.expectOne(caminho);
    expect(pedido.request.body).toEqual({nome: 'Ana Souza'});
    pedido.flush({id: cliente.id, nome: 'Ana Souza'});
    http.expectOne(request => request.url === '/clientes').flush({itens: [{id: cliente.id, nome: 'Ana Souza'}], proximo: null});
    fixture.detectChanges();
    const detalhe = fixture.nativeElement.querySelector('.client-detail') as HTMLElement;
    expect(detalhe.textContent).toContain('Ana Souza');
    expect(detalhe.textContent).toContain('Nome atualizado.');
    expect(fixture.nativeElement.querySelector('#rename-name')).toBeNull();
    expect(fixture.nativeElement.querySelector('.client-list').textContent).toContain('Ana Souza');
  });

  it('valida o nome antes de enviar e descarta sem alterar', async () => {
    const fixture = await abrirCadastro();
    botao(fixture, 'Editar nome')!.click();
    fixture.detectChanges();
    await digitar(fixture, '  ');
    botao(fixture, 'Salvar nome')!.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.client-detail [role="alert"]').textContent)
      .toContain('Informe o nome do cliente');
    http.expectNone(caminho);
    botao(fixture, 'Descartar')!.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#rename-name')).toBeNull();
    expect(fixture.nativeElement.querySelector('.client-detail').textContent).toContain('Cliente Exemplo');
  });

  it('informa cliente não encontrado sem trocar o nome exibido', async () => {
    const fixture = await abrirCadastro();
    botao(fixture, 'Editar nome')!.click();
    fixture.detectChanges();
    await digitar(fixture, 'Ana');
    botao(fixture, 'Salvar nome')!.click();
    http.expectOne(caminho).flush({detail: 'x'}, {status: 404, statusText: 'Not Found'});
    fixture.detectChanges();
    const detalhe = fixture.nativeElement.querySelector('.client-detail') as HTMLElement;
    expect(detalhe.textContent).toContain('Cliente não encontrado.');
    expect(detalhe.textContent).not.toContain('Nome atualizado.');
  });
});
