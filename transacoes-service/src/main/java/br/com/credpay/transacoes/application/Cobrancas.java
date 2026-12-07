package br.com.credpay.transacoes.application;

import java.util.UUID;
import java.util.List;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.PedidoCobranca;
import br.com.credpay.transacoes.domain.SituacaoCobranca;

public interface Cobrancas {
    Cobranca criar(UUID contaId, UUID chave, PedidoCobranca pedido);
    Resultado registrarRecebimento(UUID contaId, UUID cobrancaId, LocalDate dataRecebimento);
    Resultado buscar(UUID contaId, UUID cobrancaId);
    Pagina listar(UUID contaId, int limite, UUID apos, SituacaoCobranca situacao);
    Resumo resumo(UUID contaId);
    /** Cancela uma cobrança sem recebimento; repetir devolve o cancelamento original. */
    Resultado cancelar(UUID contaId, UUID cobrancaId);
    /** Altera descrição, valor e vencimento de uma cobrança pendente; o cliente não muda. */
    Resultado alterar(UUID contaId, UUID cobrancaId, Alteracao alteracao);

    record Alteracao(String descricao, BigDecimal valor, LocalDate vencimento) { }

    record Resultado(UUID id, UUID clienteId, String clienteNome, String descricao, BigDecimal valor,
                     String moeda, LocalDate vencimento, Instant criadaEm, SituacaoCobranca situacao,
                     RecebimentoResultado recebimento, CancelamentoResultado cancelamento, Instant alteradaEm) { }

    record RecebimentoResultado(LocalDate dataRecebimento, Instant registradoEm, String origem) { }

    record CancelamentoResultado(Instant canceladaEm) { }

    record Pagina(List<Resultado> itens, UUID proximo) {
        public Pagina { itens = List.copyOf(itens); }
    }

    /** Totais da conta: em aberto inclui as vencidas; recebido no mês usa a data do recebimento. */
    record Resumo(Total emAberto, Total vencidas, Total recebidoNoMes) { }

    record Total(long quantidade, BigDecimal valor) { }
}
