import { WakeOptions, waitForBackend } from './backend-wake';

function harness(responses: Array<number | 'network'>, maxMs = 180_000) {
  let clock = 0;
  const calls: Array<{url: string; method: string | undefined}> = [];
  const options: WakeOptions = {
    fetch: async (url, init) => {
      calls.push({url, method: init.method});
      clock += 1_000;
      const next = responses.shift() ?? 200;
      if (next === 'network') throw new TypeError('Failed to fetch');
      return new Response(null, {status: next});
    },
    sleep: async ms => { clock += ms; },
    now: () => clock,
    attemptMs: 15_000,
    intervalMs: 3_000,
    maxMs
  };
  return {options, calls};
}

describe('Espera do servidor gratuito', () => {
  it('servidor ativo responde na primeira leitura', async () => {
    const {options, calls} = harness([200]);
    await expect(waitForBackend(options)).resolves.toBe(true);
    expect(calls).toEqual([{url: '/auth/metodos', method: 'GET'}]);
  });

  it('repete somente a leitura enquanto a plataforma acorda', async () => {
    const {options, calls} = harness([504, 502, 'network', 503, 200]);
    await expect(waitForBackend(options)).resolves.toBe(true);
    expect(calls).toHaveLength(5);
    expect(calls.every(call => call.method === 'GET' && call.url === '/auth/metodos')).toBe(true);
  });

  it('resposta de aplicação diferente de indisponível encerra a espera', async () => {
    const {options, calls} = harness([401]);
    await expect(waitForBackend(options)).resolves.toBe(true);
    expect(calls).toHaveLength(1);
  });

  it('desiste no limite e deixa a interface mostrar o erro', async () => {
    const {options, calls} = harness(Array(1000).fill(504), 20_000);
    await expect(waitForBackend(options)).resolves.toBe(false);
    expect(calls.length).toBeGreaterThan(1);
    expect(calls.length).toBeLessThan(10);
  });
});
