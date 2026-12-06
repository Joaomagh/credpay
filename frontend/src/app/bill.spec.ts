import { billAmount, billDate, billDescription } from './bill';

describe('Regras de uma cobrança', () => {
  it.each([
    ['250,5', '250.50'], ['10.5', '10.50'], ['0001.00', '1.00'], ['1.500,50', '1500.50'], ['1.000,00', '1000.00'],
    ['12.345.678,9', '12345678.90'], ['1500,50', '1500.50'],
    ['12345678901234567,89', '12345678901234567.89'], ['0.01', '0.01']
  ])('normaliza o valor %s sem conversão para Number', (input, expected) => {
    expect(billAmount(input)).toBe(expected);
  });

  it.each(['0', '-1', '1.0011', '100000000000000000', '1.50,00', '1,500.00', '12.34.567,00', 'NaN', '1e17'])('recusa valor %s', input => {
    expect(() => billAmount(input)).toThrow();
  });

  it.each(['1.500', '10.000', '1.000.000'])('recusa %s ambíguo e orienta a usar vírgula nos centavos', input => {
    expect(() => billAmount(input)).toThrow('Use vírgula para os centavos. Exemplo: 1.500,00.');
  });

  it.each(['2024-02-29', '2026-11-28', '0001-01-01', '9999-12-31'])('aceita data civil %s', input => {
    expect(billDate(input)).toBe(input);
  });

  it.each(['2026-02-29', '2026-1-1', '0000-01-01', '2026-11-28T00:00:00Z'])('recusa data %s', input => {
    expect(() => billDate(input)).toThrow();
  });

  it('normaliza espaços e conta caracteres Unicode na descrição', () => {
    expect(billDescription('\u00a0 Serviço mensal \u3000')).toBe('Serviço mensal');
    expect(billDescription('😀'.repeat(240))).toBe('😀'.repeat(240));
  });

  it.each([' ', 'a'.repeat(241), 'Serviço\nmensal', '\ud800'])('recusa descrição inválida', input => {
    expect(() => billDescription(input)).toThrow();
  });
});
