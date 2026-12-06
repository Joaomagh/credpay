import { UUID } from './transaction';

export interface BillDraft { clienteId: string; descricao: string; valor: string; moeda: 'BRL'; vencimento: string }
export interface Bill extends BillDraft { id: string; criadaEm: string }
export interface BillIntent { key: string; pedido: BillDraft }

export function billAmount(value: string): string {
  const typed = value.trim();
  // "1.500,50": ponto agrupa milhares e vírgula separa centavos (como o brasileiro digita).
  // "1.500" sem vírgula é ambíguo (mil e quinhentos ou um e meio?), então pedimos a vírgula em vez de adivinhar.
  if (/^\d{1,3}(?:\.\d{3})+$/.test(typed)) throw new Error('Use vírgula para os centavos. Exemplo: 1.500,00.');
  const grouped = /^\d{1,3}(?:\.\d{3})+,\d+$/.test(typed);
  const raw = (grouped ? typed.replaceAll('.', '') : typed).replace(',', '.');
  if (raw.length > 128 || !/^\d+(?:\.\d+)?$/.test(raw)) throw new Error('Informe um valor positivo em reais.');
  const [whole, fraction = ''] = raw.split('.');
  const integer = whole.replace(/^0+(?=\d)/, '');
  let end = fraction.length;
  while (end > 0 && fraction[end - 1] === '0') end--;
  const significant = fraction.slice(0,end);
  if (integer.length > 17 || significant.length > 2 || !/[1-9]/.test(integer + significant)) {
    throw new Error('Use até 17 dígitos inteiros e duas casas decimais, sem arredondamento.');
  }
  return integer + '.' + significant.padEnd(2, '0');
}

export function billDate(value: string): string {
  if (!/^[0-9]{4}-[0-9]{2}-[0-9]{2}$/.test(value) || value.startsWith('0000-')) {
    throw new Error('Informe uma data de vencimento válida.');
  }
  const parsed = new Date(value + 'T00:00:00Z');
  if (!Number.isFinite(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== value) {
    throw new Error('Informe uma data de vencimento válida.');
  }
  return value;
}

export function billDescription(value: string): string {
  const invalid = () => new Error('Informe a descrição, com até 240 caracteres.');
  if (/[\u0000-\u001f\u007f-\u009f\ud800-\udfff]/u.test(value)) throw invalid();
  const characters = Array.from(value);
  let start = 0;
  let end = characters.length;
  while (start < end && /^\p{White_Space}$/u.test(characters[start])) start++;
  while (end > start && /^\p{White_Space}$/u.test(characters[end - 1])) end--;
  if (end - start < 1 || end - start > 240) throw invalid();
  return characters.slice(start, end).join('');
}

export function billDraft(value: unknown): BillDraft {
  const data = value as Partial<BillDraft> | null;
  if (!data || typeof data.clienteId !== 'string' || !UUID.test(data.clienteId)
      || typeof data.descricao !== 'string' || typeof data.valor !== 'string'
      || data.moeda !== 'BRL' || typeof data.vencimento !== 'string') {
    throw new Error('Dados da cobrança inválidos.');
  }
  return {clienteId:data.clienteId.toLowerCase(), descricao:billDescription(data.descricao),
    valor:billAmount(data.valor), moeda:'BRL', vencimento:billDate(data.vencimento)};
}

export function billReceipt(value: unknown, expected: BillDraft): Bill {
  const data = value as Partial<Bill> | null;
  const invalid = () => new Error('Não foi possível confirmar os dados da cobrança.');
  if (!data || typeof data.id !== 'string' || !UUID.test(data.id) || typeof data.criadaEm !== 'string') {
    throw invalid();
  }
  billInstant(data.criadaEm);
  const draft = billDraft(data);
  if (draft.clienteId !== expected.clienteId || draft.descricao !== expected.descricao
      || draft.valor !== expected.valor || draft.vencimento !== expected.vencimento
      || data.descricao !== draft.descricao) throw invalid();
  return {...draft,id:data.id,criadaEm:data.criadaEm};
}

export function billInstant(value: string): string {
  const instant = new Date(value);
  if (!/^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(?:\.[0-9]{1,6})?Z$/.test(value)
      || !Number.isFinite(instant.getTime()) || instant.toISOString().slice(0,19) !== value.slice(0,19)) {
    throw new Error('Não foi possível confirmar o instante da cobrança.');
  }
  billDate(value.slice(0,10));
  return value;
}
