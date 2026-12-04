package br.com.credpay.transacoes.application;

import java.time.Clock;
import java.time.Duration;

/** Expurgo das contas da demonstração pública sem acesso dentro do prazo de inatividade. */
public class ExpurgoContasDemo {

    /** Cada rodada é uma transação curta; o restante fica para a próxima execução agendada. */
    private static final int RODADAS_POR_EXECUCAO = 20;

    private final AtividadeContas atividade;
    private final Clock relogio;
    private final Duration inatividade;
    private final int lote;

    public ExpurgoContasDemo(AtividadeContas atividade, Clock relogio, Duration inatividade, int lote) {
        if (inatividade.compareTo(Duration.ofDays(1)) < 0) {
            throw new IllegalArgumentException("prazo de inatividade deve ser de pelo menos um dia");
        }
        if (lote < 1) {
            throw new IllegalArgumentException("lote do expurgo deve ser positivo");
        }
        this.atividade = atividade;
        this.relogio = relogio;
        this.inatividade = inatividade;
        this.lote = lote;
    }

    /** @return total de contas removidas nesta execução */
    public int executar() {
        var limite = relogio.instant().minus(inatividade);
        int total = 0;
        for (int rodada = 0; rodada < RODADAS_POR_EXECUCAO; rodada++) {
            int removidas = atividade.expurgarInativasAntesDe(limite, lote);
            total += removidas;
            if (removidas < lote) {
                break;
            }
        }
        return total;
    }
}
