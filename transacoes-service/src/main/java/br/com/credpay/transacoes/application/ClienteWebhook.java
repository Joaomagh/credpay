package br.com.credpay.transacoes.application;

public interface ClienteWebhook {
    /** @return o status HTTP recebido, ou 0 quando não houve resposta (rede, tempo esgotado, destino recusado). */
    int enviar(EnvioWebhook envio);
}
