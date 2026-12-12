package br.com.credpay.transacoes.application;

import java.util.UUID;

public record EnvioWebhook(String url, String evento, UUID entregaId, String assinatura, String corpo) {
    @Override
    public String toString() { return "EnvioWebhook[evento=" + evento + ", entrega=" + entregaId + "]"; }
}
