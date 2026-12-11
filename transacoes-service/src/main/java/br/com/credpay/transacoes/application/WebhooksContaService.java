package br.com.credpay.transacoes.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.domain.SegredoWebhook;
import br.com.credpay.transacoes.domain.UrlWebhook;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class WebhooksContaService implements WebhooksConta {
    private final WebhookContaRepository repository;
    private final Clock relogio;
    private final boolean permitirRedeLocal;
    private final SecureRandom aleatorio = new SecureRandom();

    WebhooksContaService(WebhookContaRepository repository, @Qualifier("clock") Clock relogio,
                         @Value("${credpay.webhooks.permitir-rede-local:false}") boolean permitirRedeLocal) {
        this.repository = repository;
        this.relogio = relogio;
        this.permitirRedeLocal = permitirRedeLocal;
    }

    @Override
    @Transactional
    public Configurado configurar(UUID contaId, String url) {
        var destino = UrlWebhook.de(url, permitirRedeLocal);
        var segredo = SegredoWebhook.gerar(aleatorio);
        var agora = relogio.instant().truncatedTo(ChronoUnit.MICROS);
        repository.salvar(contaId, destino.valor(), segredo.valor(), agora);
        return new Configurado(destino.valor(), segredo.valor(), agora);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Resumo> consultar(UUID contaId) {
        return repository.buscar(contaId);
    }
}
