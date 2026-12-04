import { HttpErrorResponse } from '@angular/common/http';
import { quotaMessage } from './quota-message';

const conflict = (error: unknown) => new HttpErrorResponse({status: 409, statusText: 'Conflict', error});

describe('mensagem de cota da demonstração', () => {
  it('monta o texto a partir do recurso e do limite informados pela API', () => {
    expect(quotaMessage(conflict({cota: 'clientes', limite: 10, detail: 'texto do servidor'})))
      .toBe('Limite da demonstração atingido: até 10 clientes por conta.');
    expect(quotaMessage(conflict({cota: 'cobrancas', limite: 30})))
      .toBe('Limite da demonstração atingido: até 30 cobranças por conta.');
  });

  it('aceita o corpo como texto JSON, usado nas rotas de cobrança para preservar valores exatos', () => {
    expect(quotaMessage(conflict('{"cota":"cobrancas","limite":30}')))
      .toBe('Limite da demonstração atingido: até 30 cobranças por conta.');
    expect(quotaMessage(conflict('{texto inválido'))).toBeUndefined();
  });

  it.each([
    ['conflito de idempotência', conflict({detail: 'conflito'})],
    ['recurso desconhecido', conflict({cota: 'contas', limite: 1})],
    ['limite inválido', conflict({cota: 'clientes', limite: '10'})],
    ['limite fora da faixa', conflict({cota: 'clientes', limite: 0})],
    ['outro status', new HttpErrorResponse({status: 422, error: {cota: 'clientes', limite: 10}})],
    ['erro que não é HTTP', new Error('falha')]
  ])('ignora %s', (_nome, error) => {
    expect(quotaMessage(error)).toBeUndefined();
  });
});
