package br.com.credpay.transacoes.application;

import java.time.Instant;
import java.util.UUID;

/** Último acesso das contas e remoção física das inativas, com tudo o que pertence a elas. */
public interface AtividadeContas {

    void registrarAcesso(UUID contaId, Instant instante);

    /**
     * Remove até {@code lote} contas com último acesso anterior a {@code limite}, junto com recebimentos, cobranças,
     * clientes e vínculos externos. Contas com transações do simulador legado são preservadas.
     *
     * @return quantidade de contas removidas
     */
    int expurgarInativasAntesDe(Instant limite, int lote);
}
