package br.com.credpay.transacoes.application;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import br.com.credpay.transacoes.domain.ChaveIdempotencia;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;
import br.com.credpay.transacoes.domain.SituacaoPagamento;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Criação idempotente: a trava da chave serializa requisições simultâneas na mesma conta; quem chega depois
 * encontra o pagamento gravado e recebe o mesmo resultado, ou conflito se o pedido mudou.
 */
@Service
class PagamentosService implements Pagamentos {
    private final PagamentoRepository repository;
    private final Clock relogio;
    private final ApplicationEventPublisher eventos;

    PagamentosService(PagamentoRepository repository, @Qualifier("clock") Clock relogio,
                      ApplicationEventPublisher eventos) {
        this.repository = repository;
        this.relogio = relogio;
        this.eventos = eventos;
    }

    @Override
    @Transactional
    public Pagamento criar(UUID contaId, ChaveIdempotencia chave, PedidoPagamento pedido) {
        if (contaId == null || chave == null || pedido == null) {
            throw new IllegalArgumentException("conta, chave e pedido devem ser informados");
        }
        repository.bloquearChave(contaId, chave);
        var existente = repository.buscarPorChave(contaId, chave);
        if (existente.isPresent()) {
            var original = existente.orElseThrow();
            if (!original.pedido().equals(pedido)) { throw new ConflitoIdempotenciaException(); }
            return original;
        }
        var pagamento = new Pagamento(UUID.randomUUID(), contaId, pedido, SituacaoPagamento.PENDENTE,
                relogio.instant().truncatedTo(ChronoUnit.MICROS));
        repository.inserir(chave, pagamento);
        eventos.publishEvent(new PagamentoCriado(pagamento.id()));
        return pagamento;
    }

    @Override
    @Transactional(readOnly = true)
    public Pagamento buscar(UUID contaId, UUID pagamentoId) {
        if (contaId == null || pagamentoId == null) {
            throw new IllegalArgumentException("conta e pagamento devem ser informados");
        }
        return repository.buscarPorId(contaId, pagamentoId).orElseThrow(PagamentoNaoEncontradoException::new);
    }
}
