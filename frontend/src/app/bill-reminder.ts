import { BillStatus } from './bill-query';
import { displayAmount } from './transaction';

/**
 * Mensagem educada para o dono do negócio colar no WhatsApp ou no e-mail do cliente. O CredPay não envia nada:
 * a pessoa revisa e manda pelo canal dela. Pagas e canceladas não têm o que lembrar.
 */
export function billReminder(bill: {situacao: BillStatus; descricao: string; valor: string; vencimento: string}): string {
  const data = bill.vencimento.split('-').reverse().join('/');
  const inicio = `Olá, tudo bem? Passando para lembrar da cobrança "${bill.descricao}", de R$ ${displayAmount(bill.valor)}`;
  if (bill.situacao === 'VENCIDA') {
    return `${inicio}, que venceu em ${data}. Se você já pagou, por favor desconsidere esta mensagem. Obrigado!`;
  }
  return bill.situacao === 'ABERTA' ? `${inicio}, com vencimento em ${data}. Obrigado!` : '';
}
