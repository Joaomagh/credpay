import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Observable } from 'rxjs';
import { SessionApi } from './session-api';

// Cadastro e login calculam PBKDF2 na API; com 0,1 CPU no Render Free isso leva segundos.
// O proxy espera até 25 s nessas rotas, então a interface não pode desistir antes dele.
describe('prazo das rotas com hash de senha', () => {
  let api: SessionApi;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(SessionApi);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => { http.verify(); vi.useRealTimers(); });

  it.each([
    ['/auth/login', (api: SessionApi): Observable<unknown> => api.login('pessoa@example.com', 'ensaio-ficticio')],
    ['/auth/registro', (api: SessionApi): Observable<unknown> => api.register('pessoa@example.com', 'ensaio-ficticio')]
  ])('espera %s além de 8 s e desiste depois do proxy', async (path, call) => {
    vi.useFakeTimers();
    let timedOut = false;
    call(api).subscribe({ error: (e: Error) => timedOut = e.name === 'TimeoutError' });
    http.expectOne('/auth/csrf').flush({ token: 'csrf-ficticio' });
    const post = http.expectOne(path);
    await vi.advanceTimersByTimeAsync(25_000);
    expect(post.cancelled).toBe(false);
    expect(timedOut).toBe(false);
    await vi.advanceTimersByTimeAsync(1000);
    expect(timedOut).toBe(true);
    expect(post.cancelled).toBe(true);
  });
});
