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

    record Resultado(UUID id, UUID clienteId, String clienteNome, String descricao, BigDecimal valor,
                     String moeda, LocalDate vencimento, Instant criadaEm, SituacaoCobranca situacao,
                     RecebimentoResultado recebimento) { }

    record RecebimentoResultado(LocalDate dataRecebimento, Instant registradoEm, String origem) { }

    record Pagina(List<Resultado> itens, UUID proximo) {
        public Pagina { itens = List.copyOf(itens); }
    }
}
