package br.com.credpay.transacoes.application;

import java.util.UUID;

/** Trava a conta até o fim da transação e conta os registros do recurso, para a cota não ser excedida por corrida. */
public interface ContagemConta {

    long bloquearEContar(UUID contaId, LimitesConta.Recurso recurso);
}
