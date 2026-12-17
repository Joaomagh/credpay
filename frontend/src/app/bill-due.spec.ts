import { dueLabel, saoPauloToday } from './bill-due';

describe('Vencimento relativo', () => {
  it('usa o dia civil de São Paulo, não o do navegador nem o UTC', () => {
    // 02h UTC do dia 4 ainda é 23h do dia 3 em São Paulo.
    expect(saoPauloToday(new Date('2026-12-04T02:00:00Z'))).toBe('2026-12-03');
    expect(saoPauloToday(new Date('2026-12-04T03:00:00Z'))).toBe('2026-12-04');
  });

  it('conta os dias de atraso de uma cobrança vencida', () => {
    expect(dueLabel({situacao:'VENCIDA', vencimento:'2026-11-28'}, '2026-12-03')).toBe('atrasada há 5 dias');
    expect(dueLabel({situacao:'VENCIDA', vencimento:'2026-12-02'}, '2026-12-03')).toBe('atrasada há 1 dia');
  });

  it('atravessa meses e anos pelo calendário, sem horário de verão', () => {
    expect(dueLabel({situacao:'VENCIDA', vencimento:'2026-12-30'}, '2027-01-02')).toBe('atrasada há 3 dias');
    expect(dueLabel({situacao:'ABERTA', vencimento:'2027-03-01'}, '2027-02-27')).toBe('vence em 2 dias');
  });

  it('avisa o que vence hoje, amanhã e nos próximos dias', () => {
    expect(dueLabel({situacao:'ABERTA', vencimento:'2026-12-03'}, '2026-12-03')).toBe('vence hoje');
    expect(dueLabel({situacao:'ABERTA', vencimento:'2026-12-04'}, '2026-12-03')).toBe('vence amanhã');
    expect(dueLabel({situacao:'ABERTA', vencimento:'2026-12-10'}, '2026-12-03')).toBe('vence em 7 dias');
  });

  it('não inventa prazo para pagas, canceladas ou quando o relógio local discorda do servidor', () => {
    expect(dueLabel({situacao:'PAGA', vencimento:'2026-11-28'}, '2026-12-03')).toBe('');
    expect(dueLabel({situacao:'CANCELADA', vencimento:'2026-12-10'}, '2026-12-03')).toBe('');
    // O servidor decide o atraso; perto da meia-noite os relógios podem discordar por um dia.
    expect(dueLabel({situacao:'ABERTA', vencimento:'2026-12-02'}, '2026-12-03')).toBe('');
    expect(dueLabel({situacao:'VENCIDA', vencimento:'2026-12-03'}, '2026-12-03')).toBe('em atraso');
  });
});
