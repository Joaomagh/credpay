import { TestBed } from '@angular/core/testing';
import { BillIntent } from './bill';
import { BillJournal } from './bill-journal';

const account='11111111-1111-4111-8111-111111111111';
const other='55555555-5555-4555-8555-555555555555';
const storageEntry='credpay.billing.v1.'+account;
const otherEntry='credpay.billing.v1.'+other;
const intent: BillIntent = {key:'33333333-3333-4333-8333-333333333333',pedido:{
  clienteId:'22222222-2222-4222-8222-222222222222',descricao:'Serviço mensal',
  valor:'12345678901234567.89',moeda:'BRL',vencimento:'2026-11-28'}};
const receipt={...intent.pedido,id:'44444444-4444-4444-8444-444444444444',criadaEm:'2026-11-28T12:00:00.123456Z'};

describe('Recuperação do pedido de cobrança por conta',()=>{
  let journal: BillJournal;
  beforeEach(()=>{
    sessionStorage.removeItem(storageEntry); sessionStorage.removeItem(otherEntry);
    journal=TestBed.inject(BillJournal);
  });
  afterEach(()=>{
    vi.restoreAllMocks(); sessionStorage.removeItem(storageEntry); sessionStorage.removeItem(otherEntry);
  });

  it('recupera chave e pedido exatos após recriar o serviço, sem misturar contas',()=>{
    journal.save(account,intent,null);
    TestBed.resetTestingModule();
    const restored=TestBed.inject(BillJournal);
    expect(restored).not.toBe(journal);
    expect(restored.load(account)).toEqual({version:1,intent,receipt:null});
    expect(journal.load(other)).toBeNull();
  });

  it('preserva recibo e limpa somente o pedido da conta atual',()=>{
    journal.save(account,intent,receipt);
    journal.save(other,intent,null);
    expect(journal.load(account)?.receipt).toEqual(receipt);
    journal.clear(account);
    expect(journal.load(account)).toBeNull();
    expect(journal.load(other)?.intent).toEqual(intent);
  });

  it.each(['{',JSON.stringify({version:2,intent,receipt:null}),
    JSON.stringify({version:1,intent:{...intent,key:'invalida'},receipt:null}),
    JSON.stringify({version:1,intent,receipt:{...receipt,valor:'1.00'}})])('recusa registro corrompido',raw=>{
    sessionStorage.setItem(storageEntry,raw);
    expect(()=>journal.load(account)).toThrow();
    expect(sessionStorage.getItem(storageEntry)).toBe(raw);
  });

  it('propaga indisponibilidade de armazenamento em vez de perder o pedido silenciosamente',()=>{
    vi.spyOn(Storage.prototype,'setItem').mockImplementation(()=>{throw new Error('Storage unavailable');});
    expect(()=>journal.save(account,intent,null)).toThrow();
  });
});
