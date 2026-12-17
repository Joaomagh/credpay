import { billDetail, billPage, BillStatus } from './bill-query';

const id = '44444444-4444-4444-8444-444444444444';
const item = {id, clienteId:'22222222-2222-4222-8222-222222222222', clienteNome:'Cliente de ensaio',
  descricao:'Serviço mensal', valor:'12345678901234567.89', moeda:'BRL', vencimento:'2026-11-28',
  criadaEm:'2026-11-28T12:00:00.123456Z', situacao:'VENCIDA', recebimento:null, cancelamento:null, alteradaEm:null};
const receipt = {dataRecebimento:'2026-11-28', registradoEm:'2026-11-29T12:00:00.123456Z', origem:'MANUAL'};

describe('Leitura de cobranças', () => {
  it('preserva nome, vencimento civil, situação do servidor e dinheiro exato', () => {
    expect(billDetail(item)).toEqual(item);
  });

  it('lê recebimento manual somente quando a cobrança está paga', () => {
    expect(billDetail({...item, situacao:'PAGA', recebimento:receipt}).recebimento).toEqual(receipt);
  });

  it.each([
    {...item, clienteNome:' Cliente '}, {...item, clienteNome:'a'.repeat(121)},
    {...item, situacao:'PAGA'}, {...item, situacao:'APROVADA'}, {...item, recebimento:receipt},
    {...item, situacao:'PAGA', recebimento:{...receipt, origem:'BANCO'}},
    {...item, situacao:'PAGA', recebimento:{...receipt, dataRecebimento:'2026-02-30'}},
    {...item, situacao:'PAGA', recebimento:{...receipt, registradoEm:'2026-02-30T12:00:00Z'}},
    {...item, valor:123.4}, {...item, valor:'1.001'}, {...item, descricao:' Serviço mensal '}
  ])('recusa resposta inconsistente ou fora do contrato', value => {
    expect(() => billDetail(value)).toThrow();
  });

  it.each(['ABERTA', 'VENCIDA', 'PAGA', 'CANCELADA'] as BillStatus[])('aceita lista vazia no filtro %s', status => {
    expect(billPage({itens:[],proximo:null},status)).toEqual({itens:[],proximo:null});
  });

  it('abertas inclui vencidas e aceita cursor correspondente ao último item', () => {
    expect(billPage({itens:[item],proximo:id},'ABERTA')).toEqual({itens:[item],proximo:id});
  });

  it('aceita a ordem por vencimento, mais atrasada primeiro, mesmo com identificadores fora de ordem', () => {
    const atrasada = {...item, id:'55555555-5555-4555-8555-555555555555', vencimento:'2026-11-10'};
    const futura = {...item, id:'33333333-3333-4333-8333-333333333333', vencimento:'2026-12-01', situacao:'ABERTA'};
    expect(billPage({itens:[atrasada,futura],proximo:futura.id},'ABERTA','66666666-6666-4666-8666-666666666666'))
      .toEqual({itens:[atrasada,futura],proximo:futura.id});
  });

  it.each([
    [{itens:[item],proximo:null},'PAGA',null],
    [{itens:[{...item,vencimento:'2026-12-01',situacao:'ABERTA'},item],proximo:null},'ABERTA',null],
    [{itens:[{...item,situacao:'ABERTA'}],proximo:null},'VENCIDA',null],
    [{itens:[item,item],proximo:null},'ABERTA',null],
    [{itens:[item],proximo:item.clienteId},'ABERTA',null],
    [{itens:[item],proximo:null},'ABERTA',id],
    [{itens:[],proximo:id},'ABERTA',null],
    [{itens:Array(21).fill(item),proximo:null},'ABERTA',null],
    [{itens:[item,{...item,id:item.clienteId}],proximo:null},'ABERTA',null]
  ] as const)('recusa mistura de filtro, cursor, repetição ou ordem inválidos', (value,status,after) => {
    expect(() => billPage(value,status,after)).toThrow();
  });
});
