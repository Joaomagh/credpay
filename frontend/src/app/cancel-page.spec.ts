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

describe('Cancelar cobrança no detalhe',()=>{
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

  it('pede confirmação explicando o efeito antes de enviar',()=>{
    const fixture=mount();
    click(fixture,'Cancelar cobrança');
    const text=fixture.nativeElement.textContent as string;
    expect(text).toContain('A cobrança sai dos totais e das listas em aberto, mas continua no histórico.');
    expect(button(fixture,'Confirmar cancelamento')).toBeDefined();
    http.expectNone(path+'/cancelamento');
    click(fixture,'Manter cobrança');
    expect(button(fixture,'Confirmar cancelamento')).toBeUndefined();
    http.expectNone(path+'/cancelamento');
  });

  it('confirma uma vez e troca o formulário pelo registro do cancelamento',()=>{
    const fixture=mount();
    click(fixture,'Cancelar cobrança');
    click(fixture,'Confirmar cancelamento');
    expect(button(fixture,'Cancelando…')?.disabled).toBe(true);
    const request=http.expectOne(path+'/cancelamento');
    expect(request.request.body).toBe('{}');
    request.flush(cancelled); fixture.detectChanges();
    const text=fixture.nativeElement.textContent as string;
    expect(text).toContain('Cobrança cancelada');
    expect(text).toContain('27/11/2026, 16:00');
    expect(text).toContain('Cancelada');
    expect(fixture.nativeElement.querySelector('#receipt-date')).toBeNull();
    expect(button(fixture,'Cancelar cobrança')).toBeUndefined();
    expect(fixture.nativeElement.querySelector('[role="status"]')?.textContent).toContain('Cobrança cancelada na sua conta.');
  });

  it('conflito informa que já foi recebida e permite conferir sem repetir o envio',()=>{
    const fixture=mount();
    click(fixture,'Cancelar cobrança');
    click(fixture,'Confirmar cancelamento');
    http.expectOne(path+'/cancelamento').flush({detail:'Esta cobrança já foi recebida e não pode ser cancelada.'},
      {status:409,statusText:'Conflict'});
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.cancel-area [role="alert"]')?.textContent)
      .toContain('Esta cobrança já foi recebida. Confira o registro.');
    click(fixture,'Conferir cobrança');
    http.expectOne(path).flush(paid); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Recebimento informado manualmente');
    expect(button(fixture,'Cancelar cobrança')).toBeUndefined();
  });

  it('cobrança paga ou já cancelada não oferece cancelamento nem recebimento',()=>{
    const pagaFixture=mount(paid);
    expect(button(pagaFixture,'Cancelar cobrança')).toBeUndefined();
    pagaFixture.destroy();
    const fixture=mount(cancelled);
    expect(button(fixture,'Cancelar cobrança')).toBeUndefined();
    expect(fixture.nativeElement.querySelector('#receipt-date')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Cobrança cancelada');
  });
});
