import { Bill, billDraft, billReceipt, billDate, billInstant } from './bill';
import { normalizeClientName } from './client';
import { UUID } from './transaction';

export type BillStatus = 'ABERTA' | 'VENCIDA' | 'PAGA' | 'CANCELADA';
export interface ManualReceipt { dataRecebimento: string; registradoEm: string; origem: 'MANUAL' }
export interface Cancellation { canceladaEm: string }
export interface BillDetail extends Bill {
  clienteNome: string;
  situacao: BillStatus;
  recebimento: ManualReceipt | null;
  cancelamento: Cancellation | null;
  alteradaEm: string | null;
}
export interface BillPage { itens: BillDetail[]; proximo: string | null }
export interface BillTotal { quantidade: number; valor: string }
/** Em aberto inclui as vencidas; recebido no mês usa a data informada no recebimento. */
export interface BillSummary { emAberto: BillTotal; vencidas: BillTotal; recebidoNoMes: BillTotal }

export function billDetail(value: unknown): BillDetail {
  const data = value as Partial<BillDetail> | null;
  if (!data || typeof data.clienteNome !== 'string' || normalizeClientName(data.clienteNome) !== data.clienteNome
      || !['ABERTA','VENCIDA','PAGA','CANCELADA'].includes(data.situacao ?? '')) throw invalid();
  const draft = billDraft(data);
  const bill = billReceipt(data,draft);
  let recebimento: ManualReceipt | null = null;
  if (data.situacao === 'PAGA') {
    const receipt = data.recebimento;
    if (!receipt || typeof receipt.dataRecebimento !== 'string' || typeof receipt.registradoEm !== 'string'
        || receipt.origem !== 'MANUAL') throw invalid();
    billDate(receipt.dataRecebimento);
    billInstant(receipt.registradoEm);
    recebimento = {dataRecebimento:receipt.dataRecebimento, registradoEm:receipt.registradoEm, origem:'MANUAL'};
  } else if (data.recebimento !== null) throw invalid();
  // A API anterior não envia o campo: ausente vale como "sem cancelamento".
  let cancelamento: Cancellation | null = null;
  if (data.situacao === 'CANCELADA') {
    const cancellation = data.cancelamento;
    if (!cancellation || typeof cancellation.canceladaEm !== 'string') throw invalid();
    billInstant(cancellation.canceladaEm);
    cancelamento = {canceladaEm:cancellation.canceladaEm};
  } else if (data.cancelamento !== null && data.cancelamento !== undefined) throw invalid();
  return {...bill,id:bill.id.toLowerCase(), clienteNome:data.clienteNome,
    situacao:data.situacao as BillStatus, recebimento, cancelamento, alteradaEm:changedAt(data.alteradaEm)};
}

export function billPage(value: unknown, status: BillStatus, after: string | null = null): BillPage {
  const data = value as Partial<BillPage> | null;
  if (!data || !Array.isArray(data.itens) || data.itens.length > 20
      || (data.proximo !== null && (typeof data.proximo !== 'string' || !UUID.test(data.proximo)))) throw invalid();
  const itens = data.itens.map(billDetail);
  // Mais urgente primeiro: vencimento crescente, desempate pelo id. O cursor é o id do último item da página anterior.
  const cursor = after?.toLowerCase() ?? null;
  let previous: BillDetail | null = null;
  for (const item of itens) {
    const outside = status === 'ABERTA' ? item.situacao !== 'ABERTA' && item.situacao !== 'VENCIDA' : item.situacao !== status;
    const outOfOrder = previous !== null && (item.vencimento < previous.vencimento
      || (item.vencimento === previous.vencimento && item.id <= previous.id));
    if (item.id === cursor || outOfOrder || outside) {
      throw invalid();
    }
    previous = item;
  }
  if (data.proximo && data.proximo.toLowerCase() !== itens.at(-1)?.id) throw invalid();
  return {itens,proximo:data.proximo?.toLowerCase() ?? null};
}

/** Ausente (API anterior) ou nulo significa que a cobrança nunca foi alterada. */
function changedAt(value: unknown): string | null {
  if (value === undefined || value === null) return null;
  if (typeof value !== 'string') throw invalid();
  billInstant(value);
  return value;
}

function invalid(): Error { return new Error('Resposta da consulta de cobranças fora do contrato.'); }
