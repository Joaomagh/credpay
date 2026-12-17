import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AUTH_REQUIRED } from './auth-mode';
import { BillListPage } from './bill-list-page';
import { SessionContext } from './session-context';

const account={id:'11111111-1111-4111-8111-111111111111',usuario:'conta-ensaio',csrf:'csrf-ensaio'};
const id='44444444-4444-4444-8444-444444444444';
const item='{"id":"'+id+'","clienteId":"22222222-2222-4222-8222-222222222222",'
  +'"clienteNome":"Cliente Exemplo","descricao":"Serviço mensal","valor":12345678901234567.89,"moeda":"BRL",'
  +'"vencimento":"2026-11-28","criadaEm":"2026-11-28T12:00:00Z","situacao":"VENCIDA","recebimento":null}';
const summary='{"emAberto":{"quantidade":3,"valor":1500.50},"vencidas":{"quantidade":1,"valor":100.00},'
  +'"recebidoNoMes":{"quantidade":0,"valor":0.00}}';

describe('Lista de cobranças da conta',()=>{
  let http: HttpTestingController;
  let context: SessionContext;
  beforeEach(()=>{
    TestBed.configureTestingModule({imports:[BillListPage],providers:[provideHttpClient(),provideHttpClientTesting(),
      provideRouter([]),{provide:AUTH_REQUIRED,useValue:true}]});
    http=TestBed.inject(HttpTestingController);
    context=TestBed.inject(SessionContext);
    context.confirm(account);
  });
  afterEach(()=>http.verify());

  function mount(empty=false,next: string|null=null): ComponentFixture<BillListPage> {
    const fixture=TestBed.createComponent(BillListPage); fixture.detectChanges();
    const request=http.expectOne(r=>r.url==='/cobrancas');
    expect(request.request.params.get('situacao')).toBe('ABERTA');
    request.flush('{"itens":['+(empty?'':item)+'],"proximo":'+JSON.stringify(next)+'}');
    http.expectOne('/cobrancas/resumo').flush(summary);
    fixture.detectChanges();
    return fixture;
  }

  function click(fixture: ComponentFixture<BillListPage>,label: string) {
    const button=Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button'))
      .find(button=>button.textContent?.trim()===label);
    expect(button).toBeDefined(); button!.click(); fixture.detectChanges();
  }

  it('mostra cliente, valor exato, vencimento e situação sem UUIDs',()=>{
    const root=mount().nativeElement as HTMLElement;
    expect(root.textContent).toContain('Cliente Exemplo');
    expect(root.textContent).toContain('Serviço mensal');
    expect(root.textContent).toContain('12.345.678.901.234.567,89');
    expect(root.textContent).toContain('28/11/2026');
    expect(root.textContent).toContain('Vencida');
    expect(root.textContent).not.toContain(id);
    expect(root.querySelector('a[href="/financeiro/cobrancas/'+id+'"]')).not.toBeNull();
  });

  it('mostra há quantos dias a cobrança está atrasada pelo calendário de São Paulo',()=>{
    vi.useFakeTimers({toFake:['Date']});
    vi.setSystemTime(new Date('2026-12-03T12:00:00Z'));
    try {
      const root=mount().nativeElement as HTMLElement;
      expect(root.querySelector('.bill-due')?.textContent).toContain('atrasada há 5 dias');
    } finally { vi.useRealTimers(); }
  });

  it('mostra estado vazio útil com criação disponível, sem totais inventados',()=>{
    const root=mount(true).nativeElement as HTMLElement;
    expect(root.textContent).toContain('Nenhuma cobrança em aberto');
    expect(root.querySelector('a[href="/financeiro/cobrancas/nova"]')?.textContent).toContain('Nova cobrança');
  });

  it('trocar filtro limpa itens anteriores e reinicia cursor',()=>{
    const fixture=mount(false,id);
    click(fixture,'Pagas');
    expect(fixture.nativeElement.textContent).not.toContain('Cliente Exemplo');
    const request=http.expectOne(r=>r.url==='/cobrancas');
    expect(request.request.params.get('situacao')).toBe('PAGA');
    expect(request.request.params.has('apos')).toBe(false);
    request.flush('{"itens":[],"proximo":null}'); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Nenhum recebimento registrado');
    expect(fixture.nativeElement.querySelector('[aria-pressed="true"]')?.textContent).toContain('Pagas');
  });

  it('avança por cursor sem permitir duplo carregamento e volta ao início',()=>{
    const fixture=mount(false,id);
    click(fixture,'Próxima página'); click(fixture,'Próxima página');
    const request=http.expectOne(r=>r.url==='/cobrancas');
    expect(request.request.params.get('apos')).toBe(id);
    request.flush('{"itens":[],"proximo":null}'); fixture.detectChanges();
    click(fixture,'Primeira página');
    const first=http.expectOne(r=>r.url==='/cobrancas');
    expect(first.request.params.has('apos')).toBe(false);
    first.flush('{"itens":[],"proximo":null}');
  });

  it('explica limite temporário e permite tentar carregar novamente',()=>{
    const fixture=TestBed.createComponent(BillListPage); fixture.detectChanges();
    http.expectOne(r=>r.url==='/cobrancas').flush(null,{status:429,statusText:'Too Many Requests',headers:{'Retry-After':'17'}});
    http.expectOne('/cobrancas/resumo').flush(null,{status:429,statusText:'Too Many Requests'});
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('17 s');
    click(fixture,'Atualizar lista');
    http.expectOne(r=>r.url==='/cobrancas').flush('{"itens":[],"proximo":null}');
    http.expectOne('/cobrancas/resumo').flush(summary);
  });

  it('retira os dados ao trocar de conta sem fazer nova consulta',()=>{
    const fixture=mount();
    context.confirm({...account,id:'55555555-5555-4555-8555-555555555555'}); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('Cliente Exemplo');
    http.expectNone(r=>r.url==='/cobrancas');
  });

  it('mostra totais em aberto, vencidos e recebidos no mês acima da lista',()=>{
    const root=mount().nativeElement as HTMLElement;
    const cards=Array.from(root.querySelectorAll('.summary-card'))
      .map(card=>Array.from(card.children).map(part=>part.textContent?.trim()).join(' '));
    expect(cards).toEqual(['Em aberto R$ 1.500,50 3 cobranças','Vencidas R$ 100,00 1 cobrança',
      'Recebido no mês R$ 0,00 nenhum recebimento']);
    expect(root.querySelector('.summary-card.overdue')?.textContent).toContain('Vencidas');
  });

  it('não mostra totais inventados quando o resumo falha, e a lista continua',()=>{
    const fixture=TestBed.createComponent(BillListPage); fixture.detectChanges();
    http.expectOne(r=>r.url==='/cobrancas').flush('{"itens":['+item+'],"proximo":null}');
    http.expectOne('/cobrancas/resumo').flush('{"emAberto":null}');
    fixture.detectChanges();
    const root=fixture.nativeElement as HTMLElement;
    expect(root.querySelector('.summary-card')).toBeNull();
    expect(root.textContent).toContain('Não foi possível carregar os totais.');
    expect(root.textContent).toContain('Cliente Exemplo');
  });

  it('filtra canceladas e explica que continuam no histórico',()=>{
    const fixture=mount();
    click(fixture,'Canceladas');
    const request=http.expectOne(r=>r.url==='/cobrancas');
    expect(request.request.params.get('situacao')).toBe('CANCELADA');
    request.flush('{"itens":[],"proximo":null}'); fixture.detectChanges();
    const text=fixture.nativeElement.textContent as string;
    expect(text).toContain('Nenhuma cobrança cancelada');
    expect(text).toContain('Cobranças canceladas ficam guardadas aqui e não entram nos totais.');
  });

  it('trocar filtro ou página não consulta o resumo de novo',()=>{
    const fixture=mount(false,id);
    click(fixture,'Vencidas');
    http.expectOne(r=>r.url==='/cobrancas').flush('{"itens":[],"proximo":null}');
    http.expectNone('/cobrancas/resumo');
  });
});
