import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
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

  it('oferece nova cobrança na navegação do produto',()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),provideRouter(consoleRoutes),
      {provide:AUTH_REQUIRED,useValue:true}]});
    const fixture=TestBed.createComponent(App); fixture.detectChanges();
    const link=(fixture.nativeElement as HTMLElement).querySelector('nav a[href="/financeiro/cobrancas/nova"]');
    expect(link?.textContent).toContain('Nova cobrança');
  });

  it('não libera criação de cobranças no perfil legado anônimo',async()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),provideRouter(consoleRoutes),
      {provide:AUTH_REQUIRED,useValue:false}]});
    const harness=await RouterTestingHarness.create('/financeiro/cobrancas/nova');
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Nova transação');
    TestBed.inject(HttpTestingController).expectNone(request=>request.url==='/clientes');
  });
});
