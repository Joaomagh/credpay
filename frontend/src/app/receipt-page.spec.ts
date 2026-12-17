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
const nextId='55555555-5555-4555-8555-555555555555';
const path='/cobrancas/'+id;
const body='{"id":"'+id+'","clienteId":"22222222-2222-4222-8222-222222222222",'
  +'"clienteNome":"Cliente Exemplo","descricao":"Serviço mensal","valor":250.00,"moeda":"BRL",'
  +'"vencimento":"2026-11-01","criadaEm":"2026-10-30T12:00:00Z","situacao":"VENCIDA","recebimento":null}';
function paid(date='2026-11-03') {
  return body.replace('"VENCIDA"','"PAGA"').replace('"recebimento":null',
    '"recebimento":{"dataRecebimento":"'+date+'","registradoEm":"2026-11-04T12:00:00Z","origem":"MANUAL"}');
}

describe('Registrar recebimento no detalhe',()=>{
  let http: HttpTestingController;
  let params: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  beforeEach(()=>{
    params=new BehaviorSubject(convertToParamMap({id}));
    TestBed.configureTestingModule({imports:[BillDetailPage],providers:[provideHttpClient(),provideHttpClientTesting(),
      provideRouter([]),{provide:AUTH_REQUIRED,useValue:true},{provide:ActivatedRoute,useValue:{paramMap:params}}]});
    TestBed.inject(SessionContext).confirm(account); http=TestBed.inject(HttpTestingController);
  });
  afterEach(()=>http.verify());

  function mount(response=body): ComponentFixture<BillDetailPage> {
    const fixture=TestBed.createComponent(BillDetailPage); fixture.detectChanges();
    http.expectOne(path).flush(response); fixture.detectChanges(); return fixture;
  }
  async function fill(fixture: ComponentFixture<BillDetailPage>,date='2026-11-03',confirmed=true) {
    await fixture.whenStable();
    const input=fixture.nativeElement.querySelector('#receipt-date') as HTMLInputElement;
    const confirmation=fixture.nativeElement.querySelector('#receipt-confirm') as HTMLInputElement;
    expect(input).not.toBeNull(); expect(confirmation).not.toBeNull();
    input.value=date; input.dispatchEvent(new Event('input',{bubbles:true}));
    confirmation.checked=confirmed; confirmation.dispatchEvent(new Event('change',{bubbles:true}));
    await fixture.whenStable();
  }
  function submit(fixture: ComponentFixture<BillDetailPage>) {
    const form=fixture.nativeElement.querySelector('form') as HTMLFormElement;
    expect(form).not.toBeNull();
    form.dispatchEvent(new Event('submit',{bubbles:true,cancelable:true})); fixture.detectChanges();
  }
  function click(fixture: ComponentFixture<BillDetailPage>,label: string) {
    const button=Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button'))
      .find(button=>button.textContent?.trim()===label);
    expect(button).toBeDefined(); button!.click(); fixture.detectChanges();
  }

  it('exige data explícita e confirmação do valor integral com rótulos associados',()=>{
    const root=mount().nativeElement as HTMLElement;
    // Só o formulário de recebimento: o lembrete para o cliente tem rótulo próprio fora dele.
    const labels=Array.from(root.querySelectorAll<HTMLLabelElement>('form label'));
    expect(labels).toHaveLength(2);
    expect(labels.every(label=>!!label.control)).toBe(true);
    expect(root.textContent).toContain('Confirmo que recebi o valor integral de R$ 250,00');
  });

  it('não envia sem data ou sem confirmação',async()=>{
    const fixture=mount(); submit(fixture);
    expect(fixture.nativeElement.textContent).toContain('Informe uma data de recebimento válida.');
    await fill(fixture,'2026-11-03',false); submit(fixture);
    expect(fixture.nativeElement.textContent).toContain('Confirme o recebimento do valor integral.');
    http.expectNone(path+'/recebimento');
  });

  it('bloqueia envio duplo, confirma e troca o formulário pelo histórico manual',async()=>{
    const fixture=mount(); await fill(fixture); submit(fixture); submit(fixture);
    const request=http.expectOne(path+'/recebimento');
    expect((fixture.nativeElement.querySelector('#receipt-date') as HTMLInputElement).readOnly).toBe(true);
    request.flush(paid()); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Recebimento registrado na sua conta.');
    expect(fixture.nativeElement.textContent).toContain('Recebimento informado manualmente');
    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain(id);
  });

  it('resposta perdida mantém a mesma data e não reenvia até ação explícita',async()=>{
    const fixture=mount(); await fill(fixture); submit(fixture);
    const first=http.expectOne(path+'/recebimento');
    const original=first.request.body;
    first.flush(null,{status:0,statusText:'Unknown Error'}); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Não foi possível confirmar o recebimento.');
    expect((fixture.nativeElement.querySelector('#receipt-date') as HTMLInputElement).readOnly).toBe(true);
    http.expectNone(path+'/recebimento');
    click(fixture,'Tentar registrar novamente');
    const retry=http.expectOne(path+'/recebimento');
    expect(retry.request.body).toBe(original); retry.flush(paid());
  });

  it.each([400,422])('erro definitivo %s libera correção e nova confirmação da data',async status=>{
    const fixture=mount(); await fill(fixture,'2026-11-05'); submit(fixture);
    http.expectOne(path+'/recebimento').flush(null,{status,statusText:'Rejected'}); fixture.detectChanges();
    await fixture.whenStable();
    expect((fixture.nativeElement.querySelector('#receipt-date') as HTMLInputElement).readOnly).toBe(false);
    expect((fixture.nativeElement.querySelector('#receipt-confirm') as HTMLInputElement).checked).toBe(false);
    await fill(fixture); submit(fixture);
    const request=http.expectOne(path+'/recebimento');
    expect(request.request.body).toBe('{"dataRecebimento":"2026-11-03"}'); request.flush(paid());
  });

  it('conflito orienta conferir registro e mostra a data persistida sem sobrescrever',async()=>{
    const fixture=mount(); await fill(fixture); submit(fixture);
    http.expectOne(path+'/recebimento').flush(null,{status:409,statusText:'Conflict'}); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Já existe um recebimento com outra data.');
    expect((fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement).disabled).toBe(true);
    click(fixture,'Conferir cobrança');
    http.expectOne(path).flush(paid('2026-11-02')); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('02/11/2026');
    expect(fixture.nativeElement.textContent).not.toContain('Recebimento registrado na sua conta.');
    http.expectNone(path+'/recebimento');
  });

  it('reabrir cobrança paga consulta o histórico sem repetir POST',()=>{
    const fixture=mount(paid());
    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Recebimento informado manualmente');
    http.expectNone(path+'/recebimento');
  });

  it('429 informa espera e mantém a data da tentativa',async()=>{
    const fixture=mount(); await fill(fixture); submit(fixture);
    http.expectOne(path+'/recebimento').flush(null,{status:429,statusText:'Limited',headers:{'Retry-After':'17'}});
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('17 s');
    expect((fixture.nativeElement.querySelector('#receipt-date') as HTMLInputElement).value).toBe('2026-11-03');
    http.expectNone(path+'/recebimento');
  });

  it('trocar cobrança cancela observação da escrita e limpa a data anterior',async()=>{
    const fixture=mount(); await fill(fixture); submit(fixture);
    const pending=http.expectOne(path+'/recebimento');
    params.next(convertToParamMap({id:nextId})); fixture.detectChanges();
    expect(pending.cancelled).toBe(true);
    http.expectOne('/cobrancas/'+nextId).flush(body.replace(id,nextId)); fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('#receipt-date') as HTMLInputElement).value).toBe('');
    expect((fixture.nativeElement.querySelector('#receipt-confirm') as HTMLInputElement).checked).toBe(false);
  });
});
