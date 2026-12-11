package br.com.credpay.transacoes.infrastructure.pagamentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import br.com.credpay.transacoes.application.PagamentoCriado;
import br.com.credpay.transacoes.application.ProcessamentoPagamentos;
import org.junit.jupiter.api.Test;

class AgendaPagamentosTest {

    private final ProcessamentoPagamentos processamento = mock(ProcessamentoPagamentos.class);

    private ProcessamentoPagamentosConfiguration.AgendaPagamentos agenda(int lote) {
        return new ProcessamentoPagamentosConfiguration.AgendaPagamentos(processamento, lote);
    }

    @Test
    void naPartidaProcessaOQueFicouPendenteEDepoisSoComAviso() {
        when(processamento.processarProximo()).thenReturn(true, false);
        var agenda = agenda(20);

        assertThat(agenda.executarSeAvisado()).isEqualTo(1);
        assertThat(agenda.executarSeAvisado()).isZero();

        verify(processamento, times(2)).processarProximo();
    }

    @Test
    void semAvisoNaoConsultaOBanco() {
        when(processamento.processarProximo()).thenReturn(false);
        var agenda = agenda(20);
        agenda.executarSeAvisado();

        agenda.executarSeAvisado();
        agenda.executarSeAvisado();

        verify(processamento, times(1)).processarProximo();
    }

    @Test
    void avisoDeCriacaoAcordaOProcessamento() {
        when(processamento.processarProximo()).thenReturn(false, true, false);
        var agenda = agenda(20);
        agenda.executarSeAvisado();

        agenda.aoCriar(new PagamentoCriado(UUID.randomUUID()));

        assertThat(agenda.executarSeAvisado()).isEqualTo(1);
    }

    @Test
    void loteCheioDeixaOAvisoLigadoParaAProximaRodada() {
        when(processamento.processarProximo()).thenReturn(true, true, true, false);
        var agenda = agenda(2);

        assertThat(agenda.executarSeAvisado()).isEqualTo(2);
        assertThat(agenda.executarSeAvisado()).isEqualTo(1);
        assertThat(agenda.executarSeAvisado()).isZero();
    }

    @Test
    void varreduraSempreConsulta() {
        when(processamento.processarProximo()).thenReturn(false);
        var agenda = agenda(20);
        agenda.executarSeAvisado();

        agenda.varrer();

        verify(processamento, times(2)).processarProximo();
    }

    @Test
    void falhaDesligaOAvisoESobeParaOLog() {
        when(processamento.processarProximo()).thenThrow(new IllegalStateException("banco fora"));
        var agenda = agenda(20);

        org.assertj.core.api.Assertions.assertThatThrownBy(agenda::executarSeAvisado)
                .isInstanceOf(IllegalStateException.class);
        agenda.executarSeAvisado();

        verify(processamento, times(1)).processarProximo();
    }
}
