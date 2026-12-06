import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { consoleRoutes } from './console-routes';

describe('Política de privacidade', () => {
  beforeEach(() => TestBed.configureTestingModule({
    providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter(consoleRoutes)]
  }));

  it('abre sem login e explica dados, retenção e contato', async () => {
    const harness = await RouterTestingHarness.create('/privacidade');
    const root = harness.routeNativeElement!;
    expect(root.querySelector('h1')?.textContent).toContain('Política de privacidade');
    const texto = root.textContent ?? '';
    expect(texto).toContain('identificador da sua conta Google');
    expect(texto).toContain('7 dias');
    expect(texto).toContain('Não vendemos nem compartilhamos seus dados');
    expect(root.querySelector('a[href="https://github.com/Joaomagh/credpay/issues"]')).not.toBeNull();
  });
});
