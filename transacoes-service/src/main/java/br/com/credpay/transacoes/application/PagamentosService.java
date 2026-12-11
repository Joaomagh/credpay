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
    private final LimitesConta limites;
    private final LedgerRepository ledger;
    private final EventosWebhook webhooks;
    private final Clock relogio;
    private final ApplicationEventPublisher eventos;

    PagamentosService(PagamentoRepository repository, LimitesConta limites, LedgerRepository ledger,
                      EventosWebhook webhooks, @Qualifier("clock") Clock relogio, ApplicationEventPublisher eventos) {
        this.repository = repository;
        this.limites = limites;
        this.ledger = ledger;
        this.webhooks = webhooks;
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
        // Depois da busca pela chave: repetir um pedido já gravado nunca esbarra na cota.
        limites.exigirVaga(contaId, LimitesConta.Recurso.PAGAMENTOS);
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

    @Override
    @Transactional
    public Pagamento estornar(UUID contaId, UUID pagamentoId) {
        if (contaId == null || pagamentoId == null) {
            throw new IllegalArgumentException("conta e pagamento devem ser informados");
        }
        // A trava da linha enfileira estornos simultâneos: o segundo já lê ESTORNADO e só devolve o resultado.
        var atual = repository.bloquearPorId(contaId, pagamentoId).orElseThrow(PagamentoNaoEncontradoException::new);
        if (atual.situacao() == SituacaoPagamento.ESTORNADO) {
            return atual;
        }
        if (atual.situacao() != SituacaoPagamento.APROVADO) {
            throw new EstornoNaoPermitidoException(atual.situacao());
        }
        var estornado = atual.estornar(relogio.instant().truncatedTo(ChronoUnit.MICROS));
        repository.registrarEstorno(estornado);
        ledger.lancarEstorno(contaId, pagamentoId, estornado.lancamentosDoEstorno(), estornado.estornadoEm());
        webhooks.pagamentoEstornado(estornado);
        return estornado;
    }
}
