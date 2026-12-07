package br.com.credpay.transacoes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class SituacaoCobrancaTest {
    private static final LocalDate DIA = LocalDate.of(2026, 11, 28);
    private static final Clock AGORA = Clock.fixed(Instant.parse("2026-11-28T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void vencimentoHojePermaneceAberto() {
        assertThat(SituacaoCobranca.classificar(DIA, false, AGORA)).isEqualTo(SituacaoCobranca.ABERTA);
    }

    @Test
    void vencimentoAnteriorSemRecebimentoFicaVencido() {
        assertThat(SituacaoCobranca.classificar(DIA.minusDays(1), false, AGORA)).isEqualTo(SituacaoCobranca.VENCIDA);
    }

    @Test
    void vencimentoFuturoPermaneceAberto() {
        assertThat(SituacaoCobranca.classificar(DIA.plusDays(1), false, AGORA)).isEqualTo(SituacaoCobranca.ABERTA);
    }

    @Test
    void recebimentoPrevaleceSobreVencimentoAnteriorOuFuturo() {
        assertThat(SituacaoCobranca.classificar(DIA.minusDays(1), true, AGORA)).isEqualTo(SituacaoCobranca.PAGA);
        assertThat(SituacaoCobranca.classificar(DIA.plusDays(1), true, AGORA)).isEqualTo(SituacaoCobranca.PAGA);
    }

    @Test
    void cancelamentoPrevaleceSobreVencimento() {
        assertThat(SituacaoCobranca.classificar(DIA.minusDays(1), false, true, AGORA))
                .isEqualTo(SituacaoCobranca.CANCELADA);
        assertThat(SituacaoCobranca.classificar(DIA.plusDays(1), false, true, AGORA))
                .isEqualTo(SituacaoCobranca.CANCELADA);
        assertThat(SituacaoCobranca.classificar(DIA.minusDays(1), false, false, AGORA))
                .isEqualTo(SituacaoCobranca.VENCIDA);
    }

    @Test
    void recebidaECanceladaAoMesmoTempoEhEstadoInvalido() {
        assertThatThrownBy(() -> SituacaoCobranca.classificar(DIA, true, true, AGORA))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void usaViradaDoDiaEmSaoPauloMesmoComRelogioEmOutroFuso() {
        var antes = Clock.fixed(Instant.parse("2026-11-28T02:59:59Z"), ZoneId.of("Asia/Tokyo"));
        var depois = Clock.fixed(Instant.parse("2026-11-28T03:00:00Z"), ZoneId.of("Asia/Tokyo"));
        var vencimento = DIA.minusDays(1);
        assertThat(SituacaoCobranca.classificar(vencimento, false, antes)).isEqualTo(SituacaoCobranca.ABERTA);
        assertThat(SituacaoCobranca.classificar(vencimento, false, depois)).isEqualTo(SituacaoCobranca.VENCIDA);
    }

    @Test
    void exigeVencimento() {
        assertThatThrownBy(() -> SituacaoCobranca.classificar(null, false, AGORA))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void exigeRelogio() {
        assertThatThrownBy(() -> SituacaoCobranca.classificar(DIA, false, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
