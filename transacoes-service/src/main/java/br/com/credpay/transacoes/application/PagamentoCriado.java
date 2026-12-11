package br.com.credpay.transacoes.application;

import java.util.UUID;

/** Avisa que há um pendente novo; o processamento só acorda o banco quando isto acontece ou na varredura. */
public record PagamentoCriado(UUID pagamentoId) { }
