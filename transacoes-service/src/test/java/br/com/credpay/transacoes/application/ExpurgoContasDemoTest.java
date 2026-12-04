package br.com.credpay.transacoes.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ExpurgoContasDemoTest {

    private static final Instant AGORA = Instant.parse("2026-12-04T12:00:00Z");
    private static final Clock RELOGIO = Clock.fixed(AGORA, ZoneOffset.UTC);

    private final List<Instant> limites = new ArrayList<>();

    private AtividadeContas removendo(Integer... porRodada) {
        var respostas = new ArrayDeque<>(List.of(porRodada));
        return new AtividadeContas() {
            @Override
            public void registrarAcesso(UUID contaId, Instant instante) {
                throw new AssertionError("expurgo não registra acesso");
            }

            @Override
            public int expurgarInativasAntesDe(Instant limite, int lote) {
                assertThat(lote).isEqualTo(50);
                limites.add(limite);
                return respostas.isEmpty() ? 0 : respostas.removeFirst();
            }
        };
    }

    @Test
    void executar_deveRemoverContasSemAcessoHaMaisQueOPrazo_eRepetirEnquantoOLoteVierCheio() {
        var expurgo = new ExpurgoContasDemo(removendo(50, 50, 7), RELOGIO, Duration.ofDays(7), 50);

        assertThat(expurgo.executar()).isEqualTo(107);
        assertThat(limites).hasSize(3).containsOnly(Instant.parse("2026-11-27T12:00:00Z"));
    }

    @Test
    void executar_semContasInativas_deveConsultarUmaVez() {
        var expurgo = new ExpurgoContasDemo(removendo(0), RELOGIO, Duration.ofDays(7), 50);

        assertThat(expurgo.executar()).isZero();
        assertThat(limites).hasSize(1);
    }

    @Test
    void executar_devePararAposLimiteDeRodadas_paraNaoPrenderOBancoEmUmaUnicaExecucao() {
        var sempreCheio = new Integer[100];
        java.util.Arrays.fill(sempreCheio, 50);
        var expurgo = new ExpurgoContasDemo(removendo(sempreCheio), RELOGIO, Duration.ofDays(7), 50);

        assertThat(expurgo.executar()).isEqualTo(20 * 50);
        assertThat(limites).hasSize(20);
    }

    @Test
    void criar_deveRecusarPrazoOuLoteInvalidos() {
        assertThatThrownBy(() -> new ExpurgoContasDemo(removendo(), RELOGIO, Duration.ofHours(23), 50))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExpurgoContasDemo(removendo(), RELOGIO, Duration.ofDays(7), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
