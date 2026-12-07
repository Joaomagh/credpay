package br.com.credpay.transacoes.application;

import java.util.Optional;
import java.util.UUID;
import java.util.List;
import java.time.LocalDate;

import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.SituacaoCobranca;
import br.com.credpay.transacoes.domain.Recebimento;

public interface CobrancaRepository {
    void bloquearChave(UUID contaId, UUID chave);
    Optional<Cobranca> buscarPorChave(UUID contaId, UUID chave);
    void inserir(UUID chave, Cobranca cobranca);
    void inserirRecebimento(UUID contaId, UUID cobrancaId, Recebimento recebimento);
    Optional<CobrancaLeitura> buscarPorId(UUID contaId, UUID cobrancaId);
    List<CobrancaLeitura> listar(UUID contaId, int limite, UUID apos, SituacaoCobranca situacao, LocalDate hoje);
    Cobrancas.Resumo resumo(UUID contaId, LocalDate hoje, LocalDate inicioMes, LocalDate fimMes);
}
