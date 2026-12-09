package br.com.credpay.transacoes.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import br.com.credpay.transacoes.domain.Cancelamento;
import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.PedidoCobranca;
import br.com.credpay.transacoes.domain.Recebimento;
import br.com.credpay.transacoes.domain.SituacaoCobranca;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
class CobrancasService implements Cobrancas {
    private static final ZoneId FUSO_NEGOCIO = ZoneId.of("America/Sao_Paulo");
    private final CobrancaRepository repository;
    private final ClienteRepository clientes;
    private final Clock relogio;
    private final LimitesConta limites;

    CobrancasService(CobrancaRepository repository, ClienteRepository clientes, @Qualifier("clock") Clock relogio,
            LimitesConta limites) {
        this.repository = repository;
        this.clientes = clientes;
        this.relogio = relogio;
        this.limites = limites;
    }

    @Override
    @Transactional
    public Cobranca criar(UUID contaId, UUID chave, PedidoCobranca pedido) {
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
        clientes.buscar(contaId, pedido.clienteId()).orElseThrow(ClienteNaoEncontradoException::new);
        limites.exigirVaga(contaId, LimitesConta.Recurso.COBRANCAS);
        var cobranca = new Cobranca(UUID.randomUUID(), contaId, pedido, relogio.instant().truncatedTo(ChronoUnit.MICROS));
        repository.inserir(chave, cobranca);
        return cobranca;
    }

    @Override
    @Transactional(readOnly = true)
    public Resultado buscar(UUID contaId, UUID cobrancaId) {
        if (contaId == null || cobrancaId == null) {
            throw new IllegalArgumentException("conta e cobrança devem ser informadas");
        }
        var referencia = Clock.fixed(relogio.instant(), ZoneOffset.UTC);
        return repository.buscarPorId(contaId, cobrancaId).map(leitura -> resultado(leitura, referencia))
                .orElseThrow(CobrancaNaoEncontradaException::new);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Resultado registrarRecebimento(UUID contaId, UUID cobrancaId, LocalDate dataRecebimento) {
        if (contaId == null || cobrancaId == null || dataRecebimento == null) {
            throw new IllegalArgumentException("conta, cobrança e data de recebimento devem ser informadas");
        }
        var referencia = Clock.fixed(relogio.instant(), ZoneOffset.UTC);
        repository.bloquearCobranca(contaId, cobrancaId);
        var leitura = repository.buscarPorId(contaId, cobrancaId).orElseThrow(CobrancaNaoEncontradaException::new);
        if (leitura.cancelamento() != null) { throw new CobrancaCanceladaException(); }
        if (leitura.recebimento() != null) { return conferirRecebimento(leitura, dataRecebimento, referencia); }
        var recebimento = new Recebimento(contaId, dataRecebimento, referencia.instant());
        repository.inserirRecebimento(contaId, cobrancaId, recebimento);
        var persistida = repository.buscarPorId(contaId, cobrancaId)
                .orElseThrow(() -> new IllegalStateException("cobrança ausente após registro de recebimento"));
        return conferirRecebimento(persistida, dataRecebimento, referencia);
    }

    private Resultado conferirRecebimento(CobrancaLeitura leitura, LocalDate solicitada, Clock referencia) {
        var recebimento = leitura.recebimento();
        if (recebimento == null) { throw new IllegalStateException("recebimento ausente após tentativa de registro"); }
        if (!recebimento.dataRecebimento().equals(solicitada)) { throw new ConflitoRecebimentoException(); }
        return resultado(leitura, referencia);
    }

    @Override
    @Transactional(readOnly = true)
    public Pagina listar(UUID contaId, int limite, UUID apos, SituacaoCobranca situacao) {
        if (contaId == null || situacao == null || limite < 1 || limite > 20) {
            throw new IllegalArgumentException("informe conta, situação e limite de 1 a 20");
        }
        var referencia = Clock.fixed(relogio.instant(), ZoneOffset.UTC);
        var hoje = LocalDate.ofInstant(referencia.instant(), FUSO_NEGOCIO);
        var encontrados = repository.listar(contaId, limite + 1, apos, situacao, hoje);
        var itens = encontrados.subList(0, Math.min(limite, encontrados.size()));
        var proximo = encontrados.size() > limite ? itens.getLast().cobranca().id() : null;
        return new Pagina(itens.stream().map(leitura -> resultado(leitura, referencia)).toList(), proximo);
    }

    @Override
    @Transactional(readOnly = true)
    public Resumo resumo(UUID contaId) {
        if (contaId == null) {
            throw new IllegalArgumentException("informe a conta");
        }
        var hoje = LocalDate.ofInstant(relogio.instant(), FUSO_NEGOCIO);
        var mes = java.time.YearMonth.from(hoje);
        return repository.resumo(contaId, hoje, mes.atDay(1), mes.atEndOfMonth());
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Resultado cancelar(UUID contaId, UUID cobrancaId) {
        if (contaId == null || cobrancaId == null) {
            throw new IllegalArgumentException("conta e cobrança devem ser informadas");
        }
        var referencia = Clock.fixed(relogio.instant(), ZoneOffset.UTC);
        // A trava serializa cancelamento e recebimento da mesma cobrança: quem chega depois lê o estado já gravado.
        repository.bloquearCobranca(contaId, cobrancaId);
        var leitura = repository.buscarPorId(contaId, cobrancaId).orElseThrow(CobrancaNaoEncontradaException::new);
        if (leitura.recebimento() != null) { throw new CobrancaJaRecebidaException(); }
        if (leitura.cancelamento() != null) { return resultado(leitura, referencia); }
        repository.inserirCancelamento(contaId, cobrancaId,
                new Cancelamento(contaId, referencia.instant().truncatedTo(ChronoUnit.MICROS)));
        return repository.buscarPorId(contaId, cobrancaId).map(persistida -> resultado(persistida, referencia))
                .orElseThrow(() -> new IllegalStateException("cobrança ausente após cancelamento"));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Resultado alterar(UUID contaId, UUID cobrancaId, Alteracao alteracao) {
        if (contaId == null || cobrancaId == null || alteracao == null) {
            throw new IllegalArgumentException("conta, cobrança e alteração devem ser informadas");
        }
        var referencia = Clock.fixed(relogio.instant(), ZoneOffset.UTC);
        repository.bloquearCobranca(contaId, cobrancaId);
        var leitura = repository.buscarPorId(contaId, cobrancaId).orElseThrow(CobrancaNaoEncontradaException::new);
        if (leitura.recebimento() != null) { throw new CobrancaJaRecebidaException("alterada"); }
        if (leitura.cancelamento() != null) { throw new CobrancaCanceladaException(); }
        var atual = leitura.cobranca().pedido();
        // O cliente e a moeda vêm da cobrança gravada: a alteração só escolhe descrição, valor e vencimento.
        var novo = new PedidoCobranca(atual.clienteId(), alteracao.descricao(), alteracao.valor(), atual.moeda(),
                alteracao.vencimento());
        if (novo.equals(atual)) { return resultado(leitura, referencia); }
        repository.atualizar(contaId, cobrancaId, novo, referencia.instant().truncatedTo(ChronoUnit.MICROS));
        return repository.buscarPorId(contaId, cobrancaId).map(persistida -> resultado(persistida, referencia))
                .orElseThrow(() -> new IllegalStateException("cobrança ausente após alteração"));
    }

    private Resultado resultado(CobrancaLeitura leitura, Clock referencia) {
        var cobranca = leitura.cobranca();
        var pedido = cobranca.pedido();
        var recebimento = leitura.recebimento();
        var cancelamento = leitura.cancelamento();
        var historico = recebimento == null ? null : new RecebimentoResultado(
                recebimento.dataRecebimento(), recebimento.registradoEm(), "MANUAL");
        var cancelada = cancelamento == null ? null : new CancelamentoResultado(cancelamento.canceladaEm());
        return new Resultado(cobranca.id(), pedido.clienteId(), leitura.clienteNome(), pedido.descricao(),
                pedido.valor(), pedido.moeda(), pedido.vencimento(), cobranca.criadaEm(),
                SituacaoCobranca.classificar(pedido.vencimento(), recebimento != null, cancelamento != null, referencia),
                historico, cancelada, leitura.alteradaEm());
    }
}
