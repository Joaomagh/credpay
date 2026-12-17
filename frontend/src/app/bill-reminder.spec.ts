import { billReminder } from './bill-reminder';

const bill = {descricao:'Mensalidade de dezembro', valor:'1200.50', vencimento:'2026-12-10'};

describe('Lembrete de cobrança', () => {
  it('lembra a cobrança vencida com descrição, valor exato e data, sem constranger quem já pagou', () => {
    expect(billReminder({...bill, situacao:'VENCIDA'})).toBe('Olá, tudo bem? Passando para lembrar da cobrança '
      + '"Mensalidade de dezembro", de R$ 1.200,50, que venceu em 10/12/2026. '
      + 'Se você já pagou, por favor desconsidere esta mensagem. Obrigado!');
  });

  it('lembra a cobrança em aberto antes do vencimento', () => {
    expect(billReminder({...bill, situacao:'ABERTA'})).toBe('Olá, tudo bem? Passando para lembrar da cobrança '
      + '"Mensalidade de dezembro", de R$ 1.200,50, com vencimento em 10/12/2026. Obrigado!');
  });

  it('não gera lembrete para cobrança paga ou cancelada', () => {
    expect(billReminder({...bill, situacao:'PAGA'})).toBe('');
    expect(billReminder({...bill, situacao:'CANCELADA'})).toBe('');
  });

  it('mantém o valor exato de valores grandes, sem arredondar', () => {
    expect(billReminder({...bill, valor:'12345678901234567.89', situacao:'ABERTA'})).toContain('R$ 12.345.678.901.234.567,89');
  });
});
