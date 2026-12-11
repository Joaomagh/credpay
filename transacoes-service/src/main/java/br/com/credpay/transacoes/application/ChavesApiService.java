package br.com.credpay.transacoes.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.domain.ChaveApi;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Uma chave ativa por conta. Usar a chave conta como acesso para o expurgo de contas inativas. */
@Service
class ChavesApiService implements ChavesApi {
    private final ChaveApiRepository repository;
    private final Clock relogio;
    private final AtividadeContas atividade;
    private final SecureRandom aleatorio = new SecureRandom();

    ChavesApiService(ChaveApiRepository repository, @Qualifier("clock") Clock relogio, AtividadeContas atividade) {
        this.repository = repository;
        this.relogio = relogio;
        this.atividade = atividade;
    }

    @Override
    @Transactional
    public ChaveApi gerar(UUID contaId) {
        if (contaId == null) { throw new IllegalArgumentException("conta deve ser informada"); }
        var chave = ChaveApi.gerar(aleatorio);
        repository.substituir(contaId, chave.prefixo(), chave.hash(), relogio.instant().truncatedTo(ChronoUnit.MICROS));
        return chave;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Resumo> consultar(UUID contaId) {
        return repository.resumo(contaId);
    }

    @Override
    @Transactional
    public Optional<UUID> autenticar(String textoChave) {
        var conta = ChaveApi.hashDe(textoChave).flatMap(repository::contaDoHash);
        conta.ifPresent(id -> atividade.registrarAcesso(id, relogio.instant()));
        return conta;
    }
}
