import { BillStatus } from './bill-query';

const DIA = 86_400_000;
const calendario = new Intl.DateTimeFormat('en-CA', {timeZone:'America/Sao_Paulo', year:'numeric', month:'2-digit', day:'2-digit'});

/** Dia civil de São Paulo (AAAA-MM-DD), o mesmo relógio que o servidor usa para marcar a cobrança como vencida. */
export function saoPauloToday(now: Date = new Date()): string { return calendario.format(now); }

/**
 * Prazo em palavras ("atrasada há 5 dias", "vence amanhã"). A situação vem do servidor; o texto só conta os dias.
 * Pagas e canceladas não têm prazo, e se o relógio local discordar do servidor perto da meia-noite, nada é inventado.
 */
export function dueLabel(bill: {situacao: BillStatus; vencimento: string}, today: string): string {
  const dias = (Date.parse(bill.vencimento + 'T00:00:00Z') - Date.parse(today + 'T00:00:00Z')) / DIA;
  if (bill.situacao === 'VENCIDA') {
    if (dias >= 0) return 'em atraso';
    return -dias === 1 ? 'atrasada há 1 dia' : `atrasada há ${-dias} dias`;
  }
  if (bill.situacao !== 'ABERTA' || dias < 0) return '';
  if (dias === 0) return 'vence hoje';
  return dias === 1 ? 'vence amanhã' : `vence em ${dias} dias`;
}
