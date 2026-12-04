/**
 * Espera a API do plano gratuito acordar antes de iniciar a interface.
 *
 * No Render Free a API dorme após 15 min sem acesso e a primeira requisição pode levar mais de um minuto.
 * O proxy devolve 502/503/504 enquanto isso. Aqui só repetimos uma leitura sem efeito (GET /auth/metodos);
 * nenhum POST de cobrança, cliente ou recebimento é repetido automaticamente.
 */
export interface WakeOptions {
  fetch: (url: string, init: RequestInit) => Promise<Response>;
  sleep: (ms: number) => Promise<void>;
  now: () => number;
  attemptMs: number;
  intervalMs: number;
  maxMs: number;
}

const WAKING = new Set([502, 503, 504]);

export async function waitForBackend(options: WakeOptions): Promise<boolean> {
  const start = options.now();
  while (true) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), options.attemptMs);
    try {
      const response = await options.fetch('/auth/metodos', {method: 'GET', cache: 'no-store',
        credentials: 'same-origin', signal: controller.signal});
      if (!WAKING.has(response.status)) return true;
    } catch {
      // Rede ou tempo da tentativa esgotado: a plataforma ainda está iniciando.
    } finally {
      clearTimeout(timer);
    }
    if (options.now() - start + options.intervalMs >= options.maxMs) return false;
    await options.sleep(options.intervalMs);
  }
}

export function browserWake(): Promise<boolean> {
  return waitForBackend({
    fetch: (url, init) => fetch(url, init),
    sleep: ms => new Promise(resolve => setTimeout(resolve, ms)),
    now: () => Date.now(),
    attemptMs: 20_000,
    intervalMs: 3_000,
    maxMs: 180_000
  });
}
