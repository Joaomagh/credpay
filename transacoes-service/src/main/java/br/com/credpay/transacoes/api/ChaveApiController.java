package br.com.credpay.transacoes.api;

import java.security.Principal;
import java.util.UUID;

import br.com.credpay.transacoes.application.ChavesApi;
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

/**
 * Gera a chave de API da conta logada no painel. O texto da chave aparece só nesta resposta; o banco guarda o hash.
 * Gerar de novo substitui a anterior.
 */
@RestController
@Profile("sessao-demo")
class ChaveApiController {
    private final ChavesApi chaves;

    ChaveApiController(ChavesApi chaves) { this.chaves = chaves; }

    @PostMapping(path = "/conta/chaves-api", consumes = "application/json")
    ResponseEntity<Resposta> gerar(@RequestBody CorpoVazio corpo, Principal principal) {
        UUID conta = ContaDemoPrincipal.idDaConta(principal);
        if (conta == null) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED); }
        var chave = chaves.gerar(conta);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(new Resposta(chave.valor(), chave.prefixo()));
    }

    @GetMapping("/conta/chaves-api")
    ResponseEntity<ChavesApi.Resumo> consultar(Principal principal) {
        var resumo = chaves.consultar(WebhookContaController.conta(principal))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "nenhuma chave gerada"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(resumo);
    }

    record CorpoVazio() {
        @JsonAnySetter
        void rejeitarExtra(String campo, Object valor) {
            throw new RequisicaoPagamentoInvalidaException("Envie um objeto JSON vazio.");
        }
    }

    record Resposta(String chave, String prefixo) {
        @Override
        public String toString() { return "Resposta[prefixo=" + prefixo + ", chave=redigida]"; }
    }
}
