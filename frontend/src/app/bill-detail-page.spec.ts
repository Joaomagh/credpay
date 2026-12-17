import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { AUTH_REQUIRED } from './auth-mode';
import { BillDetailPage } from './bill-detail-page';
import { SessionContext } from './session-context';

const account={id:'11111111-1111-4111-8111-111111111111',usuario:'conta-ensaio',csrf:'csrf-ensaio'};
const id='44444444-4444-4444-8444-444444444444';
const nextId='55555555-5555-4555-8555-555555555555';
const body='{"id":"'+id+'","clienteId":"22222222-2222-4222-8222-222222222222",'
  +'"clienteNome":"Cliente Exemplo","descricao":"Serviço mensal","valor":250.00,"moeda":"BRL",'
  +'"vencimento":"2026-11-28","criadaEm":"2026-11-28T12:00:00Z","situacao":"VENCIDA","recebimento":null}';

describe('Detalhe da cobrança',()=>{
  let http: HttpTestingController;
  let params: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  beforeEach(()=>{
    params=new BehaviorSubject(convertToParamMap({id}));
    TestBed.configureTestingModule({imports:[BillDetailPage],providers:[provideHttpClient(),provideHttpClientTesting(),
      provideRouter([]),{provide:AUTH_REQUIRED,useValue:true},{provide:ActivatedRoute,useValue:{paramMap:params}}]});
    TestBed.inject(SessionContext).confirm(account);
    http=TestBed.inject(HttpTestingController);
  });
  afterEach(()=>http.verify());

  it('apresenta dados de negócio e retorno à lista sem IDs ou aprovação fictícia',()=>{
    const fixture=TestBed.createComponent(BillDetailPage); fixture.detectChanges();
    http.expectOne('/cobrancas/'+id).flush(body); fixture.detectChanges();
    const root=fixture.nativeElement as HTMLElement;
    expect(root.textContent).toContain('Cliente Exemplo');
    expect(root.textContent).toContain('Serviço mensal');
    expect(root.textContent).toContain('250,00');
    expect(root.textContent).toContain('28/11/2026');
    expect(root.textContent).toContain('Vencida');
    expect(root.textContent).not.toContain(id);
    expect(root.textContent).not.toContain('APROVADA');
    expect(root.querySelector('a[href="/financeiro/cobrancas"]')).not.toBeNull();
  });

  describe('lembrete para o cliente',()=>{
    let writeText: ReturnType<typeof vi.fn>;
    beforeEach(()=>{
      writeText=vi.fn().mockResolvedValue(undefined);
      Object.defineProperty(navigator,'clipboard',{configurable:true,value:{writeText}});
    });
    afterEach(()=>{ delete (navigator as unknown as Record<string,unknown>)['clipboard']; });

    it('copia uma mensagem pronta da cobrança vencida e explica que o CredPay não envia nada',async()=>{
      const fixture=TestBed.createComponent(BillDetailPage); fixture.detectChanges();
      http.expectOne('/cobrancas/'+id).flush(body); fixture.detectChanges();
      const root=fixture.nativeElement as HTMLElement;
      const field=root.querySelector<HTMLTextAreaElement>('#bill-reminder');
      expect(field?.value).toContain('que venceu em 28/11/2026');
      expect(root.textContent).toContain('O CredPay não envia mensagens');
      root.querySelector<HTMLButtonElement>('.copy-reminder')!.click();
      await fixture.whenStable(); fixture.detectChanges();
      expect(writeText).toHaveBeenCalledWith(field!.value);
      expect(root.querySelector('.copy-reminder')?.textContent).toContain('Mensagem copiada');
    });

    it('sem área de transferência, deixa a mensagem selecionada e diz como copiar',async()=>{
      writeText.mockRejectedValue(new DOMException('Write permission denied.','NotAllowedError'));
      Object.defineProperty(document,'execCommand',{configurable:true,value:vi.fn().mockReturnValue(false)});
      try {
        const fixture=TestBed.createComponent(BillDetailPage); fixture.detectChanges();
        http.expectOne('/cobrancas/'+id).flush(body); fixture.detectChanges();
        const root=fixture.nativeElement as HTMLElement;
        root.querySelector<HTMLButtonElement>('.copy-reminder')!.click();
        await vi.waitFor(()=>{ fixture.detectChanges(); expect(root.textContent).toContain('use Ctrl+C'); });
        const field=root.querySelector<HTMLTextAreaElement>('#bill-reminder')!;
        expect(field.selectionEnd-field.selectionStart).toBe(field.value.length);
      } finally { delete (document as unknown as Record<string,unknown>)['execCommand']; }
    });

    it('não oferece lembrete para cobrança paga',()=>{
      const fixture=TestBed.createComponent(BillDetailPage); fixture.detectChanges();
      http.expectOne('/cobrancas/'+id).flush(body.replace('"VENCIDA"','"PAGA"').replace('"recebimento":null',
        '"recebimento":{"dataRecebimento":"2026-11-28","registradoEm":"2026-11-29T01:00:00Z","origem":"MANUAL"}'));
      fixture.detectChanges();
      expect((fixture.nativeElement as HTMLElement).querySelector('#bill-reminder')).toBeNull();
    });
  });

  it('distingue data informada de registro e esclarece origem manual',()=>{
    const fixture=TestBed.createComponent(BillDetailPage); fixture.detectChanges();
    http.expectOne('/cobrancas/'+id).flush(body.replace('"VENCIDA"','"PAGA"').replace('"recebimento":null',
      '"recebimento":{"dataRecebimento":"2026-11-28","registradoEm":"2026-11-29T01:00:00Z","origem":"MANUAL"}'));
    fixture.detectChanges();
    const text=fixture.nativeElement.textContent as string;
    expect(text).toContain('Recebimento informado manualmente');
    expect(text).toContain('Data do recebimento');
    expect(text).toContain('Registrado em');
    expect(text).toContain('28/11/2026, 22:00');
    expect(text).toContain('não confirma movimentação bancária');
  });

  it('404 não revela se existe cobrança em outra conta',()=>{
    const fixture=TestBed.createComponent(BillDetailPage); fixture.detectChanges();
    http.expectOne('/cobrancas/'+id).flush(null,{status:404,statusText:'Not Found'}); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('Cobrança não encontrada.');
    expect(fixture.nativeElement.textContent).not.toContain('outra conta');
    expect(fixture.nativeElement.textContent).not.toContain('Tentar novamente');
  });

  it('trocar ID cancela consulta anterior e mostra somente o novo detalhe',()=>{
    const fixture=TestBed.createComponent(BillDetailPage); fixture.detectChanges();
    const first=http.expectOne('/cobrancas/'+id);
    params.next(convertToParamMap({id:nextId})); fixture.detectChanges();
    expect(first.cancelled).toBe(true);
    http.expectOne('/cobrancas/'+nextId).flush(body.replace(id,nextId).replace('Cliente Exemplo','Outro Cliente'));
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Outro Cliente');
    expect(fixture.nativeElement.textContent).not.toContain('Cliente Exemplo');
  });

  it('não mantém detalhe visível após sair da conta',()=>{
    const fixture=TestBed.createComponent(BillDetailPage); fixture.detectChanges();
    http.expectOne('/cobrancas/'+id).flush(body); fixture.detectChanges();
    TestBed.inject(SessionContext).clear(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('Cliente Exemplo');
  });
});
