import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { AUTH_REQUIRED } from './auth-mode';
import { consoleRoutes } from './console-routes';
import { SessionApi } from './session-api';
import { App } from './app';

const account={id:'11111111-1111-4111-8111-111111111111',usuario:'conta-ensaio',csrf:'csrf-ensaio'};

describe('Acesso à criação de cobranças',()=>{
  it('permite criar cobrança após conferir a sessão da conta',async()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),provideRouter(consoleRoutes),
      {provide:AUTH_REQUIRED,useValue:true},{provide:SessionApi,useValue:{current:()=>of(account)}}]});
    const harness=await RouterTestingHarness.create('/financeiro/cobrancas/nova');
    const http=TestBed.inject(HttpTestingController);
    http.expectOne(request=>request.url==='/clientes').flush({itens:[],proximo:null});
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Nova cobrança');
    http.verify();
  });

  it('oferece acompanhamento de cobranças na navegação do produto',()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),provideRouter(consoleRoutes),
      {provide:AUTH_REQUIRED,useValue:true}]});
    const fixture=TestBed.createComponent(App); fixture.detectChanges();
    const link=(fixture.nativeElement as HTMLElement).querySelector('nav a[href="/financeiro/cobrancas"]');
    expect(link?.textContent).toContain('Cobranças');
  });

  it('abre lista autenticada pelo endereço próprio',async()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),provideRouter(consoleRoutes),
      {provide:AUTH_REQUIRED,useValue:true},{provide:SessionApi,useValue:{current:()=>of(account)}}]});
    const harness=await RouterTestingHarness.create('/financeiro/cobrancas');
    const http=TestBed.inject(HttpTestingController);
    http.expectOne(request=>request.url==='/cobrancas').flush('{"itens":[],"proximo":null}');
    http.expectOne('/cobrancas/resumo').flush(
      '{"emAberto":{"quantidade":0,"valor":0.00},"vencidas":{"quantidade":0,"valor":0.00},"recebidoNoMes":{"quantidade":0,"valor":0.00}}');
    harness.detectChanges();
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Cobranças');
    http.verify();
  });

  it('endereço desconhecido leva às cobranças, onde ficam os totais',async()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),provideRouter(consoleRoutes),
      {provide:AUTH_REQUIRED,useValue:true},{provide:SessionApi,useValue:{current:()=>of(account)}}]});
    const harness=await RouterTestingHarness.create('/');
    const http=TestBed.inject(HttpTestingController);
    expect(TestBed.inject(Router).url).toBe('/financeiro/cobrancas');
    http.expectOne(request=>request.url==='/cobrancas').flush('{"itens":[],"proximo":null}');
    http.expectOne('/cobrancas/resumo').flush(
      '{"emAberto":{"quantidade":0,"valor":0.00},"vencidas":{"quantidade":0,"valor":0.00},"recebidoNoMes":{"quantidade":0,"valor":0.00}}');
    harness.detectChanges();
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Cobranças');
  });

  it('abre detalhe autenticado pelo endereço próprio',async()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),provideRouter(consoleRoutes),
      {provide:AUTH_REQUIRED,useValue:true},{provide:SessionApi,useValue:{current:()=>of(account)}}]});
    const id='44444444-4444-4444-8444-444444444444';
    const harness=await RouterTestingHarness.create('/financeiro/cobrancas/'+id);
    const http=TestBed.inject(HttpTestingController);
    http.expectOne('/cobrancas/'+id).flush(null,{status:404,statusText:'Not Found'});
    harness.detectChanges();
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Detalhe da cobrança');
    http.verify();
  });

  it.each(['/financeiro/cobrancas','/financeiro/cobrancas/44444444-4444-4444-8444-444444444444'])
  ('não libera consulta financeira anônima em %s',async path=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),provideRouter(consoleRoutes),
      {provide:AUTH_REQUIRED,useValue:false}]});
    const harness=await RouterTestingHarness.create(path);
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Nova transação');
    TestBed.inject(HttpTestingController).expectNone(request=>request.url.startsWith('/cobrancas'));
  });

  it('não libera criação de cobranças no perfil legado anônimo',async()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),provideRouter(consoleRoutes),
      {provide:AUTH_REQUIRED,useValue:false}]});
    const harness=await RouterTestingHarness.create('/financeiro/cobrancas/nova');
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Nova transação');
    TestBed.inject(HttpTestingController).expectNone(request=>request.url==='/clientes');
  });
});
