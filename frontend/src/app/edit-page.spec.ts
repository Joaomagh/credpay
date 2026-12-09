import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { AUTH_REQUIRED } from './auth-mode';
import { BillDetailPage } from './bill-detail-page';
import { SessionContext } from './session-context';

const account={id:'11111111-1111-4111-8111-111111111111',usuario:'conta-ensaio',csrf:'csrf-ensaio'};
const id='44444444-4444-4444-8444-444444444444';
const path='/cobrancas/'+id;
const body='{"id":"'+id+'","clienteId":"22222222-2222-4222-8222-222222222222",'
  +'"clienteNome":"Cliente Exemplo","descricao":"Serviço mensal","valor":250.00,"moeda":"BRL",'
  +'"vencimento":"2026-11-01","criadaEm":"2026-10-30T12:00:00Z","situacao":"VENCIDA","recebimento":null}';
const cancelled=body.replace('"VENCIDA"','"CANCELADA"')
  .replace('"recebimento":null','"recebimento":null,"cancelamento":{"canceladaEm":"2026-11-27T19:00:00Z"}');
const paid=body.replace('"VENCIDA"','"PAGA"').replace('"recebimento":null',
  '"recebimento":{"dataRecebimento":"2026-11-03","registradoEm":"2026-11-04T12:00:00Z","origem":"MANUAL"}');

describe('Editar cobrança no detalhe',()=>{
  let http: HttpTestingController;
  beforeEach(()=>{
    TestBed.configureTestingModule({imports:[BillDetailPage],providers:[provideHttpClient(),provideHttpClientTesting(),
      provideRouter([]),{provide:AUTH_REQUIRED,useValue:true},
      {provide:ActivatedRoute,useValue:{paramMap:new BehaviorSubject(convertToParamMap({id}))}}]});
    TestBed.inject(SessionContext).confirm(account); http=TestBed.inject(HttpTestingController);
  });
  afterEach(()=>http.verify());

  function mount(response=body): ComponentFixture<BillDetailPage> {
    const fixture=TestBed.createComponent(BillDetailPage); fixture.detectChanges();
    http.expectOne(path).flush(response); fixture.detectChanges(); return fixture;
  }
  function button(fixture: ComponentFixture<BillDetailPage>,label: string): HTMLButtonElement|undefined {
    return Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button'))
      .find(item=>item.textContent?.trim()===label);
  }
  function click(fixture: ComponentFixture<BillDetailPage>,label: string) {
    const target=button(fixture,label);
    expect(target).toBeDefined(); target!.click(); fixture.detectChanges();
  }

  const edited=body.replace('"Serviço mensal"','"Serviço trimestral"').replace('"valor":250.00','"valor":1500.50')
    .replace('"2026-11-01"','"2026-12-20"').replace('"VENCIDA"','"ABERTA"')
    .replace('"recebimento":null','"recebimento":null,"alteradaEm":"2026-11-27T19:00:00Z"');
  async function open(fixture: ComponentFixture<BillDetailPage>) {
    click(fixture,'Editar cobrança'); await fixture.whenStable(); fixture.detectChanges();
  }
  function field(fixture: ComponentFixture<BillDetailPage>,id: string): HTMLInputElement {
    return fixture.nativeElement.querySelector('#'+id) as HTMLInputElement;
  }
  async function type(fixture: ComponentFixture<BillDetailPage>,id: string,value: string) {
    const input=field(fixture,id); input.value=value; input.dispatchEvent(new Event('input'));
    await fixture.whenStable(); fixture.detectChanges();
  }

  it('abre o formulário com os dados atuais e o cliente apenas como informação',async()=>{
    const fixture=mount(); await open(fixture);
    expect(field(fixture,'edit-description').value).toBe('Serviço mensal');
    expect(field(fixture,'edit-amount').value).toBe('250,00');
    expect(field(fixture,'edit-due').value).toBe('2026-11-01');
    expect(fixture.nativeElement.querySelector('#edit-client')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('O cliente não muda. Para cobrar outro cliente, cancele e crie uma nova cobrança.');
    click(fixture,'Descartar');
    expect(field(fixture,'edit-amount')).toBeNull();
    http.expectNone(path+'/alteracao');
  });

  it('salva uma vez, mostra os dados novos e quando foi alterada',async()=>{
    const fixture=mount(); await open(fixture);
    await type(fixture,'edit-description','Serviço trimestral');
    await type(fixture,'edit-amount','1.500,50');
    await type(fixture,'edit-due','2026-12-20');
    click(fixture,'Salvar alterações');
    expect(button(fixture,'Salvando…')?.disabled).toBe(true);
    const request=http.expectOne(path+'/alteracao');
    expect(request.request.body).toBe('{"descricao":"Serviço trimestral","valor":1500.50,"vencimento":"2026-12-20"}');
    request.flush(edited); fixture.detectChanges();
    const text=fixture.nativeElement.textContent as string;
    expect(fixture.nativeElement.querySelector('[role="status"]')?.textContent).toContain('Cobrança atualizada.');
    expect(text).toContain('R$ 1.500,50');
    expect(text).toContain('20/12/2026');
    expect(text).toContain('Alterada em');
    expect(text).toContain('27/11/2026, 16:00');
    expect(field(fixture,'edit-amount')).toBeNull();
  });

  it('valor ambíguo é corrigido antes de enviar',async()=>{
    const fixture=mount(); await open(fixture);
    await type(fixture,'edit-amount','1.500');
    click(fixture,'Salvar alterações');
    expect(fixture.nativeElement.querySelector('.edit-form [role="alert"]')?.textContent)
      .toContain('Use vírgula para os centavos. Exemplo: 1.500,00.');
    http.expectNone(path+'/alteracao');
  });

  it('conflito orienta conferir a cobrança, que pode ter sido recebida ou cancelada',async()=>{
    const fixture=mount(); await open(fixture);
    click(fixture,'Salvar alterações');
    http.expectOne(path+'/alteracao').flush({detail:'Esta cobrança foi cancelada.'},{status:409,statusText:'Conflict'});
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.edit-form [role="alert"]')?.textContent)
      .toContain('Esta cobrança foi recebida ou cancelada. Confira o registro.');
    click(fixture,'Conferir cobrança');
    http.expectOne(path).flush(cancelled); fixture.detectChanges();
    expect(button(fixture,'Editar cobrança')).toBeUndefined();
  });

  it('cobrança paga ou cancelada não oferece edição',()=>{
    const pagaFixture=mount(paid);
    expect(button(pagaFixture,'Editar cobrança')).toBeUndefined();
    pagaFixture.destroy();
    expect(button(mount(cancelled),'Editar cobrança')).toBeUndefined();
  });
});
