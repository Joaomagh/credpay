import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AUTH_REQUIRED } from './auth-mode';
import { BillCreatePage } from './bill-create-page';
import { SessionContext } from './session-context';

const account={id:'11111111-1111-4111-8111-111111111111',usuario:'conta-ensaio',csrf:'csrf-ensaio'};
const client={id:'22222222-2222-4222-8222-222222222222',nome:'Cliente Exemplo'};
const storageEntry='credpay.billing.v1.'+account.id;

describe('Criar cobrança por cliente',()=>{
  let http: HttpTestingController;
  let context: SessionContext;
  beforeEach(()=>{
    sessionStorage.removeItem(storageEntry);
    TestBed.configureTestingModule({imports:[BillCreatePage],providers:[provideHttpClient(),provideHttpClientTesting(),
      provideRouter([]),{provide:AUTH_REQUIRED,useValue:true}]});
    http=TestBed.inject(HttpTestingController);
    context=TestBed.inject(SessionContext);
    context.confirm(account);
  });
  afterEach(()=>{
    try { http.verify(); } finally { vi.restoreAllMocks(); sessionStorage.removeItem(storageEntry); }
  });

  function mount(): ComponentFixture<BillCreatePage> {
    const fixture=TestBed.createComponent(BillCreatePage);
    fixture.detectChanges();
    http.expectOne(request=>request.url==='/clientes').flush({itens:[client],proximo:null});
    fixture.detectChanges();
    return fixture;
  }

  async function fill(fixture: ComponentFixture<BillCreatePage>,valor='250,00') {
    await fixture.whenStable();
    for (const [id,value] of Object.entries({'bill-client':client.id,'bill-description':'Serviço mensal',
      'bill-amount':valor,'bill-due':'2026-11-28'})) {
      const field=fixture.nativeElement.querySelector('#'+id) as HTMLInputElement|HTMLSelectElement;
      expect(field).not.toBeNull();
      field.value=value;
      field.dispatchEvent(new Event(field.tagName==='SELECT'?'change':'input',{bubbles:true}));
    }
    await fixture.whenStable();
  }

  function submit(fixture: ComponentFixture<BillCreatePage>) {
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit',{bubbles:true,cancelable:true}));
    fixture.detectChanges();
  }

  function receipt(value='250.00') {
    return '{"id":"44444444-4444-4444-8444-444444444444","clienteId":"'+client.id+'",'
      +'"descricao":"Serviço mensal","valor":'+value+',"moeda":"BRL","vencimento":"2026-11-28","criadaEm":"2026-11-28T12:00:00Z"}';
  }

  it('mostra clientes por nome e associa os rótulos sem expor IDs técnicos',async()=>{
    const fixture=mount(); await fixture.whenStable();
    const root=fixture.nativeElement as HTMLElement;
    expect(root.textContent).toContain(client.nome);
    expect(root.textContent).not.toContain(client.id);
    expect(Array.from(root.querySelectorAll('label')).every(label=>!!label.control)).toBe(true);
    expect(root.querySelectorAll('label').length).toBe(4);
  });

  it('recusa terceira casa decimal antes de enviar',async()=>{
    const fixture=mount(); await fill(fixture,'250,001'); submit(fixture);
    expect(fixture.nativeElement.textContent).toContain('duas casas decimais');
    http.expectNone('/cobrancas');
  });

  it('sem cliente escolhido diz qual campo falta em vez de uma mensagem genérica',async()=>{
    const fixture=mount(); await fixture.whenStable(); submit(fixture);
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('Selecione o cliente da cobrança.');
    expect(fixture.nativeElement.textContent).not.toContain('Dados da cobrança inválidos');
    http.expectNone('/cobrancas');
  });

  it('aceita valor digitado com separador de milhar e envia o valor normalizado',async()=>{
    const fixture=mount(); await fill(fixture,'1.500,50'); submit(fixture);
    const sent=http.expectOne('/cobrancas');
    expect(sent.request.body).toContain('"valor":1500.50');
    sent.flush(receipt('1500.50'),{status:201,statusText:'Created'});
  });

  it('orienta cadastrar o primeiro cliente antes de criar cobrança',async()=>{
    const fixture=TestBed.createComponent(BillCreatePage); fixture.detectChanges();
    http.expectOne(request=>request.url==='/clientes').flush({itens:[],proximo:null});
    fixture.detectChanges(); await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain('Cadastre seu primeiro cliente para criar uma cobrança.');
    expect((fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement).disabled).toBe(true);
    http.expectNone('/cobrancas');
  });

  it('bloqueia clique duplo e confirma a cobrança sem apresentar identificador técnico',async()=>{
    const fixture=mount(); await fill(fixture); submit(fixture); submit(fixture);
    const request=http.expectOne('/cobrancas');
    expect(request.request.body).toContain('"valor":250.00');
    request.flush(receipt(),{status:201,statusText:'Created'});
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Cobrança criada');
    expect(fixture.nativeElement.querySelector('a[href="/financeiro/cobrancas/44444444-4444-4444-8444-444444444444"]'))
      .not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Cliente Exemplo');
    expect(fixture.nativeElement.textContent).not.toContain('44444444-4444-4444-8444-444444444444');
    fixture.componentInstance.submit();
    http.expectNone('/cobrancas');
  });

  it('informa a cota da demonstração sem confundir com conflito de pedido',async()=>{
    const fixture=mount(); await fill(fixture); submit(fixture);
    http.expectOne('/cobrancas').flush({cota:'cobrancas',limite:30},{status:409,statusText:'Conflict'});
    fixture.detectChanges(); await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain('Limite da demonstração atingido: até 30 cobranças por conta.');
    expect(fixture.nativeElement.textContent).not.toContain('Este pedido está em conflito');
  });

  it('recupera pedido após falha e reload e repete exatamente a mesma chave e corpo',async()=>{
    const first=mount(); await fill(first); submit(first);
    const request=http.expectOne('/cobrancas');
    const body=request.request.body;
    const key=request.request.headers.get('Idempotency-Key');
    request.error(new ProgressEvent('error'));
    first.destroy();
    const restored=mount(); await restored.whenStable();
    http.expectNone('/cobrancas');
    submit(restored);
    const retry=http.expectOne('/cobrancas');
    expect(retry.request.body).toBe(body);
    expect(retry.request.headers.get('Idempotency-Key')).toBe(key);
    retry.flush(receipt(),{status:201,statusText:'Created'});
    restored.detectChanges();
    expect(restored.nativeElement.textContent).toContain('Cobrança criada');
  });

  it('restaura recibo confirmado após recarregar sem enviar outro POST',async()=>{
    const first=mount(); await fill(first); submit(first);
    http.expectOne('/cobrancas').flush(receipt(),{status:201,statusText:'Created'});
    // Recarregar a página não destrói o componente pelo Angular: o recibo continua na aba.
    const restored=mount(); await restored.whenStable(); restored.detectChanges();
    expect(restored.nativeElement.textContent).toContain('Cobrança criada');
    http.expectNone('/cobrancas');
  });

  it('ao sair da tela depois de confirmar, nova cobrança abre o formulário vazio',async()=>{
    const first=mount(); await fill(first); submit(first);
    http.expectOne('/cobrancas').flush(receipt(),{status:201,statusText:'Created'});
    first.detectChanges();
    expect(first.nativeElement.textContent).toContain('Cobrança criada');
    first.destroy();
    const next=mount(); await next.whenStable(); next.detectChanges();
    expect(next.nativeElement.textContent).not.toContain('Cobrança criada');
    expect(next.nativeElement.querySelector('#bill-description')).not.toBeNull();
    expect(sessionStorage.getItem(storageEntry)).toBeNull();
  });

  it('ao sair da tela com pedido ainda sem resposta, mantém o pedido para recuperar',async()=>{
    const first=mount(); await fill(first); submit(first);
    http.expectOne('/cobrancas').error(new ProgressEvent('error'));
    first.destroy();
    expect(sessionStorage.getItem(storageEntry)).not.toBeNull();
  });

  it('não envia quando não consegue guardar o pedido',async()=>{
    const fixture=mount(); await fill(fixture);
    vi.spyOn(Storage.prototype,'setItem').mockImplementation(()=>{throw new Error('Storage unavailable');});
    submit(fixture);
    expect(fixture.nativeElement.textContent).toContain('Nenhuma cobrança foi enviada');
    http.expectNone('/cobrancas');
  });

  it('impede o formulário antigo de enviar após trocar de conta',async()=>{
    const fixture=mount(); await fill(fixture);
    context.confirm({...account,id:'55555555-5555-4555-8555-555555555555'});
    submit(fixture);
    http.expectNone('/cobrancas');
    expect(fixture.nativeElement.textContent).not.toContain('Cliente Exemplo');
  });
});
