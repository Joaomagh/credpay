import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AUTH_REQUIRED } from './auth-mode';
import { IntegrationsPage } from './integrations-page';
import { SessionContext } from './session-context';

const conta = {id: '11111111-1111-4111-8111-111111111111', usuario: 'conta-a', csrf: 'csrf-a'};
const chave = 'cp_test_' + 'A'.repeat(43);
const segredo = 'whsec_' + 'b'.repeat(43);

describe('Integrações da conta', () => {
  let http: HttpTestingController;
  let context: SessionContext;
  beforeEach(() => {
    TestBed.configureTestingModule({imports: [IntegrationsPage], providers: [provideHttpClient(), provideHttpClientTesting(),
      {provide: AUTH_REQUIRED, useValue: true},
      {provide: Router, useValue: {url: '/conta/integracoes', navigateByUrl: vi.fn().mockResolvedValue(true)}}]});
    http = TestBed.inject(HttpTestingController);
    context = TestBed.inject(SessionContext);
    context.confirm(conta);
  });
  afterEach(() => http.verify());

  function mount(chaveAtual: object | null = null, webhookAtual: object | null = null): ComponentFixture<IntegrationsPage> {
    const fixture = TestBed.createComponent(IntegrationsPage);
    fixture.detectChanges();
    const naoEncontrado = {status: 404, statusText: 'Not Found'};
    const chaveReq = http.expectOne(r => r.method === 'GET' && r.url === '/conta/chaves-api');
    if (chaveAtual) { chaveReq.flush(chaveAtual); } else { chaveReq.flush(null, naoEncontrado); }
    const webhookReq = http.expectOne(r => r.method === 'GET' && r.url === '/conta/webhook');
    if (webhookAtual) { webhookReq.flush(webhookAtual); } else { webhookReq.flush(null, naoEncontrado); }
    fixture.detectChanges();
    return fixture;
  }

  function texto(fixture: ComponentFixture<IntegrationsPage>): string { return fixture.nativeElement.textContent; }

  function clicar(fixture: ComponentFixture<IntegrationsPage>, seletor: string) {
    (fixture.nativeElement.querySelector(seletor) as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  async function enviarUrl(fixture: ComponentFixture<IntegrationsPage>, url: string) {
    await fixture.whenStable();
    const input = fixture.nativeElement.querySelector('#webhook-url') as HTMLInputElement;
    input.value = url;
    input.dispatchEvent(new Event('input', {bubbles: true}));
    await fixture.whenStable();
    fixture.nativeElement.querySelector('form.webhook-form').dispatchEvent(new Event('submit', {bubbles: true, cancelable: true}));
    fixture.detectChanges();
  }

  it('explica a quem serve a área antes dos detalhes técnicos', () => {
    const fixture = mount();
    const root: HTMLElement = fixture.nativeElement;
    expect(root.querySelector('h1')?.textContent).toContain('Desenvolvedores');
    expect(texto(fixture)).toContain('loja online ou um sistema próprio');
    expect(texto(fixture)).toContain('não precisa configurar nada aqui');
    const passos = [...root.querySelectorAll('.how-steps li h3')].map(passo => passo.textContent?.trim());
    expect(passos).toEqual(['Gere uma chave', 'Seu sistema cria pagamentos', 'Receba o aviso']);
  });

  it('mostra um exemplo de chamada com o endereço do site e sem chave real', () => {
    const fixture = mount({prefixo: 'cp_test_AbCd', criadaEm: '2026-12-11T16:00:00Z'});
    const exemplo = fixture.nativeElement.querySelector('details.api-example pre')?.textContent ?? '';
    expect(exemplo).toContain(location.origin + '/v1/pagamentos');
    expect(exemplo).toContain('Bearer $CREDPAY_CHAVE');
    expect(exemplo).toContain('"valor":5000');
    expect(exemplo).not.toContain('cp_test_');
  });

  describe('copiar a chave', () => {
    let execCommand: ReturnType<typeof vi.fn>;
    beforeEach(() => {
      execCommand = vi.fn();
      Object.defineProperty(document, 'execCommand', {configurable: true, value: execCommand});
      Object.defineProperty(navigator, 'clipboard', {configurable: true,
        value: {writeText: vi.fn().mockRejectedValue(new DOMException('Write permission denied.', 'NotAllowedError'))}});
    });
    afterEach(() => {
      delete (document as unknown as Record<string, unknown>)['execCommand'];
      delete (navigator as unknown as Record<string, unknown>)['clipboard'];
    });

    async function chaveNova(): Promise<ComponentFixture<IntegrationsPage>> {
      const fixture = mount();
      clicar(fixture, '.generate-key');
      http.expectOne(r => r.method === 'POST').flush({chave, prefixo: chave.slice(0, 12)}, {status: 201, statusText: 'Created'});
      fixture.detectChanges();
      clicar(fixture, '.copy-key');
      await fixture.whenStable();
      fixture.detectChanges();
      return fixture;
    }

    it('copia selecionando o campo quando o navegador nega a área de transferência', async () => {
      execCommand.mockReturnValue(true);
      const fixture = await chaveNova();
      const campo = fixture.nativeElement.querySelector('#new-key') as HTMLInputElement;
      expect(execCommand).toHaveBeenCalledWith('copy');
      expect(campo.value.substring(campo.selectionStart ?? 0, campo.selectionEnd ?? 0)).toBe(chave);
      expect(fixture.nativeElement.querySelector('.copy-key').textContent).toContain('Copiada');
    });

    it('sem nenhum meio de copiar, deixa a chave selecionada e diz como copiar', async () => {
      execCommand.mockReturnValue(false);
      const fixture = await chaveNova();
      expect(fixture.nativeElement.querySelector('.copy-key').textContent).not.toContain('Copiada');
      expect(texto(fixture)).toContain('use Ctrl+C');
    });
  });

  it('conta nova mostra que ainda não há chave nem webhook', () => {
    const fixture = mount();
    expect(texto(fixture)).toContain('Nenhuma chave gerada');
    expect(texto(fixture)).toContain('Nenhum webhook configurado');
  });

  it('mostra só o prefixo da chave e a url do webhook já configurados', () => {
    const fixture = mount({prefixo: 'cp_test_AbCd', criadaEm: '2026-12-11T16:00:00Z'},
      {url: 'https://pedidos.exemplo.com/w', atualizadoEm: '2026-12-11T16:00:00Z'});
    expect(texto(fixture)).toContain('cp_test_AbCd…');
    expect(texto(fixture)).toContain('https://pedidos.exemplo.com/w');
    expect(texto(fixture)).not.toContain('whsec_');
  });

  it('gera a chave com CSRF e mostra o texto completo uma única vez', () => {
    const fixture = mount();
    clicar(fixture, '.generate-key');
    const req = http.expectOne(r => r.method === 'POST' && r.url === '/conta/chaves-api');
    expect(req.request.headers.get('X-CSRF-TOKEN')).toBe('csrf-a');
    expect(req.request.body).toEqual({});
    req.flush({chave, prefixo: chave.slice(0, 12)}, {status: 201, statusText: 'Created'});
    fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('#new-key') as HTMLInputElement).value).toBe(chave);
    expect(texto(fixture)).toContain('não será exibida de novo');

    clicar(fixture, '.dismiss-key');
    expect(fixture.nativeElement.querySelector('#new-key')).toBeNull();
    expect(texto(fixture)).toContain(chave.slice(0, 12) + '…');
  });

  it('trocar uma chave existente pede confirmação antes de invalidar a anterior', () => {
    const fixture = mount({prefixo: 'cp_test_AbCd', criadaEm: '2026-12-11T16:00:00Z'});
    clicar(fixture, '.generate-key');
    http.expectNone(r => r.method === 'POST');
    expect(texto(fixture)).toContain('a chave atual para de funcionar');
    clicar(fixture, '.confirm-key');
    http.expectOne(r => r.method === 'POST' && r.url === '/conta/chaves-api')
      .flush({chave, prefixo: chave.slice(0, 12)}, {status: 201, statusText: 'Created'});
  });

  it('recusa resposta de chave fora do contrato sem exibi-la', () => {
    const fixture = mount();
    clicar(fixture, '.generate-key');
    http.expectOne(r => r.method === 'POST').flush({chave: 'qualquer', prefixo: 'x'}, {status: 201, statusText: 'Created'});
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#new-key')).toBeNull();
    expect(fixture.nativeElement.querySelector('[role="alert"]:not([hidden])')).not.toBeNull();
  });

  it('configura o webhook e mostra o segredo uma única vez', async () => {
    const fixture = mount();
    await enviarUrl(fixture, ' https://pedidos.exemplo.com/w ');
    const req = http.expectOne(r => r.method === 'POST' && r.url === '/conta/webhook');
    expect(req.request.body).toEqual({url: 'https://pedidos.exemplo.com/w'});
    expect(req.request.headers.get('X-CSRF-TOKEN')).toBe('csrf-a');
    req.flush({url: 'https://pedidos.exemplo.com/w', segredo, atualizadoEm: '2026-12-11T16:00:00Z'});
    fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('#new-secret') as HTMLInputElement).value).toBe(segredo);

    clicar(fixture, '.dismiss-secret');
    expect(texto(fixture)).not.toContain(segredo);
    expect(texto(fixture)).toContain('https://pedidos.exemplo.com/w');
  });

  it('valida https antes de enviar', async () => {
    const fixture = mount();
    await enviarUrl(fixture, 'http://pedidos.exemplo.com/w');
    http.expectNone(r => r.method === 'POST');
    expect(texto(fixture)).toContain('Use um endereço https');
  });

  it('mostra a regra do servidor quando a url é recusada', async () => {
    const fixture = mount();
    await enviarUrl(fixture, 'https://10.0.0.1/w');
    http.expectOne(r => r.method === 'POST').flush(
      {detail: 'url do webhook deve ser https, pública, sem usuário/senha e com até 2048 caracteres'},
      {status: 422, statusText: 'Unprocessable Content'});
    fixture.detectChanges();
    expect(texto(fixture)).toContain('pública, sem usuário/senha');
    expect(fixture.nativeElement.querySelector('#new-secret')).toBeNull();
  });

  it('sem sessão não consulta nada', () => {
    context.invalidate();
    const fixture = TestBed.createComponent(IntegrationsPage);
    fixture.detectChanges();
    http.expectNone(() => true);
  });
});
