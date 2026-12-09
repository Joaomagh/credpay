package br.com.credpay.transacoes.application;

import br.com.credpay.transacoes.domain.Cancelamento;
import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.Recebimento;

public record CobrancaLeitura(Cobranca cobranca, String clienteNome, Recebimento recebimento, Cancelamento cancelamento,
                              java.time.Instant alteradaEm) {
    public CobrancaLeitura {
        if (recebimento != null && cancelamento != null) {
            throw new IllegalStateException("cobrança não pode estar recebida e cancelada ao mesmo tempo");
        }
    }
}
