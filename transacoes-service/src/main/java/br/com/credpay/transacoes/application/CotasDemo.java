package br.com.credpay.transacoes.application;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cotas por conta da demonstração pública. Sem as propriedades (Compose, testes), o limite é ilimitado e
 * nenhuma consulta extra é feita; o perfil public-platform define os valores.
 */
@Component
class CotasDemo implements LimitesConta {

    private final ContagemConta contagem;
    private final int clientes;
    private final int cobrancas;
    private final int pagamentos;

    CotasDemo(ContagemConta contagem,
            @Value("${credpay.demo.cotas.clientes:" + Integer.MAX_VALUE + "}") int clientes,
            @Value("${credpay.demo.cotas.cobrancas:" + Integer.MAX_VALUE + "}") int cobrancas,
            @Value("${credpay.demo.cotas.pagamentos:" + Integer.MAX_VALUE + "}") int pagamentos) {
        if (clientes < 1 || cobrancas < 1 || pagamentos < 1) {
            throw new IllegalArgumentException("cotas da demonstração devem ser positivas");
        }
        this.contagem = contagem;
        this.clientes = clientes;
        this.cobrancas = cobrancas;
        this.pagamentos = pagamentos;
    }

    @Override
    public void exigirVaga(UUID contaId, Recurso recurso) {
        int limite = switch (recurso) {
            case CLIENTES -> clientes;
            case COBRANCAS -> cobrancas;
            case PAGAMENTOS -> pagamentos;
        };
        if (limite == Integer.MAX_VALUE) {
            return;
        }
        if (contagem.bloquearEContar(contaId, recurso) >= limite) {
            throw new CotaContaExcedidaException(recurso, limite);
        }
    }
}
