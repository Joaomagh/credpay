package br.com.credpay.transacoes.application;

import java.util.UUID;

/** Entrega reservada para uma tentativa; url e segredo vêm nulos se a conta removeu a configuração. */
public record EntregaReservada(UUID id, String url, String segredo, String evento, String corpo, int tentativa) {
    @Override
    public String toString() { return "EntregaReservada[id=" + id + ", evento=" + evento + ", tentativa=" + tentativa + "]"; }
}
