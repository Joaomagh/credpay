package br.com.credpay.transacoes.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ChavesApiServiceTest {
    private static final UUID CONTA = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final Instant AGORA = Instant.parse("2026-12-11T13:00:00Z");

    private final Memoria repository = new Memoria();
    private final List<String> acessos = new ArrayList<>();
    private final AtividadeContas atividade = new AtividadeContas() {
        @Override
        public void registrarAcesso(UUID contaId, Instant instante) { acessos.add(contaId + "@" + instante); }

        @Override
        public int expurgarInativasAntesDe(Instant limite, int lote) { throw new UnsupportedOperationException(); }
    };
    private final ChavesApiService service =
            new ChavesApiService(repository, Clock.fixed(AGORA, ZoneOffset.UTC), atividade);

    @Test
    void consultaMostraSoPrefixoEDataDaChaveAtiva() {
        assertThat(service.consultar(CONTA)).isEmpty();
        var chave = service.gerar(CONTA);

        assertThat(service.consultar(CONTA)).hasValueSatisfying(resumo -> {
            assertThat(resumo.prefixo()).isEqualTo(chave.prefixo());
            assertThat(resumo.criadaEm()).isNotNull();
        });
    }

    @Test
    void gerarDevolveOTextoUmaVezEGuardaSoHashEPrefixo() {
        var chave = service.gerar(CONTA);

        assertThat(chave.valor()).startsWith("cp_test_");
        assertThat(repository.porConta.get(CONTA)).isEqualTo(new Registro(chave.prefixo(), chave.hash(), AGORA));
        assertThat(repository.porConta.values()).noneMatch(registro -> registro.hash().equals(chave.valor()));
    }

    @Test
    void chaveValidaIdentificaAContaERegistraAcessoParaOExpurgo() {
        var chave = service.gerar(CONTA);

        assertThat(service.autenticar(chave.valor())).contains(CONTA);
        assertThat(acessos).containsExactly(CONTA + "@" + AGORA);
    }

    @Test
    void gerarDeNovoSubstituiAChaveAnterior() {
        var antiga = service.gerar(CONTA);
        var nova = service.gerar(CONTA);

        assertThat(service.autenticar(antiga.valor())).isEmpty();
        assertThat(service.autenticar(nova.valor())).contains(CONTA);
    }

    @Test
    void textoForaDoFormatoNaoConsultaORepositorioNemRegistraAcesso() {
        assertThat(service.autenticar("cp_test_curta")).isEmpty();
        assertThat(service.autenticar(null)).isEmpty();
        assertThat(repository.consultas).isZero();
        assertThat(acessos).isEmpty();
    }

    @Test
    void chaveDesconhecidaNaoAutenticaNemRegistraAcesso() {
        assertThat(service.autenticar("cp_test_" + "a".repeat(43))).isEmpty();
        assertThat(repository.consultas).isEqualTo(1);
        assertThat(acessos).isEmpty();
    }

    @Test
    void exigeConta() {
        assertThatThrownBy(() -> service.gerar(null)).isInstanceOf(IllegalArgumentException.class);
    }

    private record Registro(String prefixo, String hash, Instant criadaEm) { }

    private static final class Memoria implements ChaveApiRepository {
        private final Map<UUID, Registro> porConta = new HashMap<>();
        private int consultas;

        @Override
        public void substituir(UUID contaId, String prefixo, String hash, Instant criadaEm) {
            porConta.put(contaId, new Registro(prefixo, hash, criadaEm));
        }

        @Override
        public Optional<ChavesApi.Resumo> resumo(UUID contaId) {
            return Optional.ofNullable(porConta.get(contaId)).map(r -> new ChavesApi.Resumo(r.prefixo(), r.criadaEm()));
        }

        @Override
        public Optional<UUID> contaDoHash(String hash) {
            consultas++;
            return porConta.entrySet().stream().filter(entrada -> entrada.getValue().hash().equals(hash))
                    .map(Map.Entry::getKey).findFirst();
        }
    }
}
