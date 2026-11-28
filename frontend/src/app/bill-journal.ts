import { DOCUMENT, Injectable, inject } from '@angular/core';
import { Bill, BillIntent, billDraft, billReceipt } from './bill';
import { UUID } from './transaction';

export interface SavedBill { version: 1; intent: BillIntent; receipt: Bill | null }

function entry(accountId: string): string {
  if (!UUID.test(accountId)) throw new Error('Conta inválida.');
  return 'credpay.billing.v1.'+accountId.toLowerCase();
}

function validate(value: unknown): SavedBill {
  const saved = value as Partial<SavedBill> | null;
  if (!saved || saved.version !== 1 || !saved.intent || typeof saved.intent.key !== 'string'
      || !UUID.test(saved.intent.key)) throw new Error('Pedido salvo inválido.');
  const pedido = billDraft(saved.intent.pedido);
  const intent = {key:saved.intent.key,pedido};
  if (saved.receipt === null) return {version:1,intent,receipt:null};
  return {version:1,intent,receipt:billReceipt(saved.receipt,pedido)};
}

@Injectable({providedIn:'root'})
export class BillJournal {
  private readonly document=inject(DOCUMENT);

  private storage(): Storage {
    const view=this.document.defaultView;
    if (!view) throw new Error('Storage unavailable');
    return view.sessionStorage;
  }

  load(accountId: string): SavedBill | null {
    const raw=this.storage().getItem(entry(accountId));
    if (raw === null) return null;
    if (raw.length > 8192) throw new Error('Pedido salvo inválido.');
    return validate(JSON.parse(raw) as unknown);
  }

  save(accountId: string, intent: BillIntent, receipt: Bill | null): void {
    const raw=JSON.stringify(validate({version:1,intent,receipt}));
    if (raw.length > 8192) throw new Error('Pedido salvo excede o limite.');
    this.storage().setItem(entry(accountId),raw);
  }

  clear(accountId: string): void { this.storage().removeItem(entry(accountId)); }
}
