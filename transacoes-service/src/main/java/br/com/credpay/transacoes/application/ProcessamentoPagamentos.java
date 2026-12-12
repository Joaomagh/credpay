package br.com.credpay.transacoes.application;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

import br.com.credpay.transacoes.domain.SituacaoPagamento;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProcessamentoPagamentos {
    private final FilaPagamentos fila;
    private final LedgerRepository ledger;
    private final EventosWebhook eventos;
    private final Clock relogio;

    ProcessamentoPagamentos(FilaPagamentos fila, LedgerRepository ledger, EventosWebhook eventos,
                            @Qualifier("clock") Clock relogio) {
        this.fila = fila;
        this.ledger = ledger;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    /** @return verdadeiro se havia um pendente e ele foi decidido nesta chamada. */
    @Transactional
    public boolean processarProximo() {
        var reservado = fila.reservarProximoPendente();
        if (reservado.isEmpty()) {
            return false;
        }
        // Decisão, lançamentos e mudança de situação confirmam juntos ou não confirmam.
        var decidido = reservado.get().decidir(relogio.instant().truncatedTo(ChronoUnit.MICROS));
        fila.registrarDecisao(decidido);
        if (decidido.situacao() == SituacaoPagamento.APROVADO) {
            ledger.lancarAprovacao(decidido.contaId(), decidido.id(), decidido.lancamentosDaAprovacao(),
                    decidido.decididoEm());
        }
        eventos.pagamentoDecidido(decidido);
        return true;
    }
}
