package br.com.credpay.transacoes.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record Pagamento(UUID id, UUID contaId, PedidoPagamento pedido, SituacaoPagamento situacao, Instant criadoEm,
                        Instant decididoEm, Instant estornadoEm) {

    /** Regra fixa do gateway fictício: aprova até R$ 1.000,00 e recusa acima. */
    public static final long LIMITE_APROVACAO_CENTAVOS = 100_000L;

    /** Pagamento ainda não decidido. */
    public Pagamento(UUID id, UUID contaId, PedidoPagamento pedido, SituacaoPagamento situacao, Instant criadoEm) {
        this(id, contaId, pedido, situacao, criadoEm, null, null);
    }

    /** Pagamento decidido e não estornado. */
    public Pagamento(UUID id, UUID contaId, PedidoPagamento pedido, SituacaoPagamento situacao, Instant criadoEm,
                     Instant decididoEm) {
        this(id, contaId, pedido, situacao, criadoEm, decididoEm, null);
    }

    /** Estorno total: só de aprovado, nunca antes da decisão; guarda o instante da decisão original. */
    public Pagamento estornar(Instant agora) {
        if (situacao != SituacaoPagamento.APROVADO) {
            throw new IllegalStateException("só pagamento aprovado pode ser estornado");
        }
        if (agora == null || agora.isBefore(decididoEm)) {
            throw new IllegalArgumentException("estorno deve ser posterior à decisão");
        }
        return new Pagamento(id, contaId, pedido, SituacaoPagamento.ESTORNADO, criadoEm, decididoEm, agora);
    }

    /** Partidas inversas às da aprovação: o valor sai do saldo a receber e volta para o pagador. */
    public List<LancamentoLedger> lancamentosDoEstorno() {
        if (situacao != SituacaoPagamento.ESTORNADO) {
            throw new IllegalStateException("só pagamento estornado gera lançamentos de estorno");
        }
        return List.of(LancamentoLedger.debito(ContaLedger.LOJISTA_A_RECEBER, pedido.valor()),
                LancamentoLedger.credito(ContaLedger.PAGADORES_EXTERNOS, pedido.valor()));
    }

    public Pagamento decidir(Instant agora) {
        if (situacao != SituacaoPagamento.PENDENTE) {
            throw new IllegalStateException("pagamento já decidido");
        }
        var decisao = pedido.valorCentavos() <= LIMITE_APROVACAO_CENTAVOS
                ? SituacaoPagamento.APROVADO : SituacaoPagamento.RECUSADO;
        return new Pagamento(id, contaId, pedido, decisao, criadoEm, agora);
    }

    /** Partidas dobradas da aprovação: sai de pagadores externos e entra no saldo a receber da conta. */
    public List<LancamentoLedger> lancamentosDaAprovacao() {
        if (situacao != SituacaoPagamento.APROVADO) {
            throw new IllegalStateException("só pagamento aprovado gera lançamentos");
        }
        return List.of(LancamentoLedger.debito(ContaLedger.PAGADORES_EXTERNOS, pedido.valor()),
                LancamentoLedger.credito(ContaLedger.LOJISTA_A_RECEBER, pedido.valor()));
    }
}
