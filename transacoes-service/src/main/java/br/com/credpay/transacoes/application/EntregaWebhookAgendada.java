package br.com.credpay.transacoes.application;

import java.util.UUID;

/** Acorda o envio de webhooks depois do commit, sem o agendador precisar consultar o banco ocioso. */
public record EntregaWebhookAgendada(UUID entregaId) { }
