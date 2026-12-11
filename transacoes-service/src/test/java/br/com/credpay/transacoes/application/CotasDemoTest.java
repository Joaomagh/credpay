package br.com.credpay.transacoes.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import br.com.credpay.transacoes.application.LimitesConta.Recurso;
import org.junit.jupiter.api.Test;

class CotasDemoTest {

    private static final UUID CONTA = UUID.fromString("9e80abcf-a0fe-4636-94ed-04fec4879e0c");

    private final List<Recurso> consultas = new ArrayList<>();

    private ContagemConta contagem(Map<Recurso, Long> totais) {
        return (conta, recurso) -> {
            assertThat(conta).isEqualTo(CONTA);
            consultas.add(recurso);
            return totais.get(recurso);
        };
    }

    @Test
    void exigirVaga_deveAceitarAteUmAbaixoDoLimite() {
        var cotas = new CotasDemo(contagem(Map.of(Recurso.CLIENTES, 9L, Recurso.COBRANCAS, 29L)), 10, 30, 100);

        assertThatCode(() -> cotas.exigirVaga(CONTA, Recurso.CLIENTES)).doesNotThrowAnyException();
        assertThatCode(() -> cotas.exigirVaga(CONTA, Recurso.COBRANCAS)).doesNotThrowAnyException();
        assertThat(consultas).containsExactly(Recurso.CLIENTES, Recurso.COBRANCAS);
    }

    @Test
    void exigirVaga_deveRecusarAoAtingirOLimiteDeCadaRecurso() {
        var cotas = new CotasDemo(contagem(Map.of(Recurso.CLIENTES, 10L, Recurso.COBRANCAS, 30L,
                Recurso.PAGAMENTOS, 100L)), 10, 30, 100);

        assertThatThrownBy(() -> cotas.exigirVaga(CONTA, Recurso.CLIENTES))
                .isInstanceOfSatisfying(CotaContaExcedidaException.class, erro -> {
                    assertThat(erro.recurso()).isEqualTo(Recurso.CLIENTES);
                    assertThat(erro.limite()).isEqualTo(10);
                });
        assertThatThrownBy(() -> cotas.exigirVaga(CONTA, Recurso.COBRANCAS))
                .isInstanceOf(CotaContaExcedidaException.class)
                .hasMessage("Limite da demonstração: até 30 cobranças por conta.");
        assertThatThrownBy(() -> cotas.exigirVaga(CONTA, Recurso.PAGAMENTOS))
                .isInstanceOf(CotaContaExcedidaException.class)
                .hasMessage("Limite da demonstração: até 100 pagamentos por conta.");
    }

    @Test
    void exigirVaga_semLimiteConfigurado_naoDeveConsultarBanco() {
        var cotas = new CotasDemo(contagem(Map.of()), Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);

        cotas.exigirVaga(CONTA, Recurso.CLIENTES);
        cotas.exigirVaga(CONTA, Recurso.COBRANCAS);

        assertThat(consultas).isEmpty();
    }

    @Test
    void criar_deveRecusarLimiteNaoPositivo() {
        assertThatThrownBy(() -> new CotasDemo(contagem(Map.of()), 0, 30, 100))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CotasDemo(contagem(Map.of()), 10, -1, 100))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CotasDemo(contagem(Map.of()), 10, 30, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
