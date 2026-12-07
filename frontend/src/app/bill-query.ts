import { Bill, billDraft, billReceipt, billDate, billInstant } from './bill';
import { normalizeClientName } from './client';
import { UUID } from './transaction';

export type BillStatus = 'ABERTA' | 'VENCIDA' | 'PAGA';
export interface ManualReceipt { dataRecebimento: string; registradoEm: string; origem: 'MANUAL' }
export interface BillDetail extends Bill {
  clienteNome: string;
  situacao: BillStatus;
  recebimento: ManualReceipt | null;
}
export interface BillPage { itens: BillDetail[]; proximo: string | null }
export interface BillTotal { quantidade: number; valor: string }
/** Em aberto inclui as vencidas; recebido no mês usa a data informada no recebimento. */
export interface BillSummary { emAberto: BillTotal; vencidas: BillTotal; recebidoNoMes: BillTotal }

export function billDetail(value: unknown): BillDetail {
  const data = value as Partial<BillDetail> | null;
  if (!data || typeof data.clienteNome !== 'string' || normalizeClientName(data.clienteNome) !== data.clienteNome
      || !['ABERTA','VENCIDA','PAGA'].includes(data.situacao ?? '')) throw invalid();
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
  return {...bill,id:bill.id.toLowerCase(), clienteNome:data.clienteNome,
    situacao:data.situacao as BillStatus, recebimento};
}

export function billPage(value: unknown, status: BillStatus, after: string | null = null): BillPage {
  const data = value as Partial<BillPage> | null;
  if (!data || !Array.isArray(data.itens) || data.itens.length > 20
      || (data.proximo !== null && (typeof data.proximo !== 'string' || !UUID.test(data.proximo)))) throw invalid();
  const itens = data.itens.map(billDetail);
  let previous = after?.toLowerCase() ?? '';
  for (const item of itens) {
    if (item.id <= previous || (status === 'ABERTA' ? item.situacao === 'PAGA' : item.situacao !== status)) {
      throw invalid();
    }
    previous = item.id;
  }
  if (data.proximo && data.proximo.toLowerCase() !== itens.at(-1)?.id) throw invalid();
  return {itens,proximo:data.proximo?.toLowerCase() ?? null};
}

function invalid(): Error { return new Error('Resposta da consulta de cobranças fora do contrato.'); }
