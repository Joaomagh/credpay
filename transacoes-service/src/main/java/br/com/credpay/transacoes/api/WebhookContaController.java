package br.com.credpay.transacoes.api;

import java.security.Principal;
import java.time.Instant;
import java.util.UUID;

import br.com.credpay.transacoes.application.WebhooksConta;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Webhook da conta logada no painel: a URL fica visível; o segredo aparece só na resposta da configuração. */
@RestController
@Profile("sessao-demo")
class WebhookContaController {
    private final WebhooksConta webhooks;

    WebhookContaController(WebhooksConta webhooks) { this.webhooks = webhooks; }

    @PostMapping(path = "/conta/webhook", consumes = "application/json")
    ResponseEntity<Configurado> configurar(@RequestBody Pedido corpo, Principal principal) {
        if (corpo.url() == null) { throw new RequisicaoPagamentoInvalidaException("Informe a url do webhook."); }
        var configurado = webhooks.configurar(conta(principal), corpo.url());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Configurado(configurado.url(), configurado.segredo(), configurado.atualizadoEm()));
    }

    @GetMapping("/conta/webhook")
    ResponseEntity<WebhooksConta.Resumo> consultar(Principal principal) {
        var resumo = webhooks.consultar(conta(principal))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "webhook não configurado"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(resumo);
    }

    static UUID conta(Principal principal) {
        var id = ContaDemoPrincipal.idDaConta(principal);
        if (id == null) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED); }
        return id;
    }

    record Pedido(String url) {
        @JsonAnySetter
        void rejeitarExtra(String campo, Object valor) {
            throw new RequisicaoPagamentoInvalidaException("Informe somente a url do webhook.");
        }
    }

    record Configurado(String url, String segredo, Instant atualizadoEm) {
        @Override
        public String toString() { return "Configurado[url=" + url + ", segredo=whsec_…]"; }
    }
}
