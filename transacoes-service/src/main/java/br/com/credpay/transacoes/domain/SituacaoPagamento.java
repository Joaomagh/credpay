package br.com.credpay.transacoes.domain;

/** PENDENTE até o agendador decidir; RECUSADO é final; APROVADO só muda para ESTORNADO (estorno total). */
public enum SituacaoPagamento {
    PENDENTE, APROVADO, RECUSADO, ESTORNADO
}
