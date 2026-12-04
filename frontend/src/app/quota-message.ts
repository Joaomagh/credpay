import { HttpErrorResponse } from '@angular/common/http';

const resources: Record<string, string> = {clientes: 'clientes', cobrancas: 'cobranças'};

/**
 * Cota cheia da demonstração: 409 com {cota, limite}. O texto é montado aqui, sem exibir o detalhe do servidor,
 * e o conflito de idempotência (também 409, sem cota) continua com a mensagem própria de cada tela.
 */
export function quotaMessage(error: unknown): string | undefined {
  if (!(error instanceof HttpErrorResponse) || error.status !== 409) return undefined;
  const body = parsed(error.error);
  if (!body || typeof body !== 'object') return undefined;
  const {cota, limite} = body as Record<string, unknown>;
  if (typeof cota !== 'string' || !Object.hasOwn(resources, cota)) return undefined;
  if (typeof limite !== 'number' || !Number.isInteger(limite) || limite < 1 || limite > 10_000) return undefined;
  return `Limite da demonstração atingido: até ${limite} ${resources[cota]} por conta.`;
}

function parsed(body: unknown): unknown {
  if (typeof body !== 'string') return body;
  if (body.length > 2048) return undefined;
  try { return JSON.parse(body) as unknown; } catch { return undefined; }
}
