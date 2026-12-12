package br.com.credpay.transacoes.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.domain.ChaveIdempotencia;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;
import br.com.credpay.transacoes.domain.SituacaoPagamento;
import org.junit.jupiter.api.Test;

class PagamentosServiceTest {
    private static final UUID CONTA = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID OUTRA = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final ChaveIdempotencia CHAVE = new ChaveIdempotencia("pedido-1042");
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-11T13:00:00.123456789Z"), ZoneOffset.UTC);

    private final Memoria repository = new Memoria();
    private final java.util.List<Object> eventos = new java.util.ArrayList<>();
    private final PagamentosService service = new PagamentosService(repository, RELOGIO, eventos::add);

    @Test
    void criaPagamentoPendenteComInstanteDoRelogio() {
        var pagamento = service.criar(CONTA, CHAVE, new PedidoPagamento(5000, "pedido-1042"));

        assertThat(pagamento.contaId()).isEqualTo(CONTA);
        assertThat(pagamento.situacao()).isEqualTo(SituacaoPagamento.PENDENTE);
        assertThat(pagamento.pedido()).isEqualTo(new PedidoPagamento(5000, "pedido-1042"));
        assertThat(pagamento.criadoEm()).isEqualTo(Instant.parse("2026-12-11T13:00:00.123456Z"));
        assertThat(repository.linhas).hasSize(1);
        assertThat(repository.travas).containsExactly(CONTA + ":pedido-1042");
    }

    @Test
    void mesmaChaveEMesmoPedidoDevolvemOPagamentoOriginalSemCriarOutro() {
        var primeiro = service.criar(CONTA, CHAVE, new PedidoPagamento(5000, null));
        var repetido = service.criar(CONTA, CHAVE, new PedidoPagamento(5000, null));
        assertThat(eventos).containsExactly(new PagamentoCriado(primeiro.id()));

        assertThat(repetido).isEqualTo(primeiro);
        assertThat(repository.linhas).hasSize(1);
    }

    @Test
    void mesmaChaveComPedidoDiferenteEConflito() {
        service.criar(CONTA, CHAVE, new PedidoPagamento(5000, null));

        assertThatThrownBy(() -> service.criar(CONTA, CHAVE, new PedidoPagamento(5001, null)))
                .isInstanceOf(ConflitoIdempotenciaException.class);
        assertThat(repository.linhas).hasSize(1);
    }

    @Test
    void chaveValeSoDentroDaConta() {
        var daConta = service.criar(CONTA, CHAVE, new PedidoPagamento(5000, null));
        var daOutra = service.criar(OUTRA, CHAVE, new PedidoPagamento(5000, null));

        assertThat(daOutra.id()).isNotEqualTo(daConta.id());
        assertThat(repository.linhas).hasSize(2);
    }

    @Test
    void consultaSoEnxergaPagamentoDaPropriaConta() {
        var pagamento = service.criar(CONTA, CHAVE, new PedidoPagamento(5000, null));

        assertThat(service.buscar(CONTA, pagamento.id())).isEqualTo(pagamento);
        assertThatThrownBy(() -> service.buscar(OUTRA, pagamento.id()))
                .isInstanceOf(PagamentoNaoEncontradoException.class);
        assertThatThrownBy(() -> service.buscar(CONTA, UUID.randomUUID()))
                .isInstanceOf(PagamentoNaoEncontradoException.class);
    }

    @Test
    void exigeContaChaveEPedido() {
        var pedido = new PedidoPagamento(5000, null);
        assertThatThrownBy(() -> service.criar(null, CHAVE, pedido)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.criar(CONTA, null, pedido)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.criar(CONTA, CHAVE, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.buscar(CONTA, null)).isInstanceOf(IllegalArgumentException.class);
    }

    private static final class Memoria implements PagamentoRepository {
        private final List<Linha> linhas = new ArrayList<>();
        private final List<String> travas = new ArrayList<>();

        private record Linha(String chave, Pagamento pagamento) { }

        @Override
        public void bloquearChave(UUID contaId, ChaveIdempotencia chave) { travas.add(contaId + ":" + chave.valor()); }

        @Override
        public Optional<Pagamento> buscarPorChave(UUID contaId, ChaveIdempotencia chave) {
            return linhas.stream().filter(linha -> linha.pagamento().contaId().equals(contaId)
                    && linha.chave().equals(chave.valor())).map(Linha::pagamento).findFirst();
        }

        @Override
        public void inserir(ChaveIdempotencia chave, Pagamento pagamento) { linhas.add(new Linha(chave.valor(), pagamento)); }

        @Override
        public Optional<Pagamento> buscarPorId(UUID contaId, UUID pagamentoId) {
            return linhas.stream().map(Linha::pagamento)
                    .filter(pagamento -> pagamento.contaId().equals(contaId) && pagamento.id().equals(pagamentoId))
                    .findFirst();
        }
    }
}
