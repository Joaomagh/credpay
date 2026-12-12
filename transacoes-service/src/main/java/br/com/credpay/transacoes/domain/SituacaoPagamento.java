package br.com.credpay.transacoes.domain;

/** PENDENTE até o agendador decidir; APROVADO e RECUSADO são finais. */
public enum SituacaoPagamento {
    PENDENTE, APROVADO, RECUSADO
}
