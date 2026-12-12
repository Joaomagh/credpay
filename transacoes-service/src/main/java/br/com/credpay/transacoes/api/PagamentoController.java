package br.com.credpay.transacoes.api;

import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.util.UUID;

import br.com.credpay.transacoes.application.Pagamentos;
import br.com.credpay.transacoes.domain.ChaveIdempotencia;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/** Contrato do gateway fictício: valores em centavos inteiros, moeda sempre BRL. */
@RestController
@Profile("sessao-demo")
class PagamentoController {
    private final Pagamentos pagamentos;

    PagamentoController(Pagamentos pagamentos) { this.pagamentos = pagamentos; }

    @PostMapping(path = "/v1/pagamentos", consumes = "application/json")
    ResponseEntity<Resposta> criar(@RequestHeader("Idempotency-Key") String chave, @RequestBody Pedido corpo,
                                   Principal principal) {
        var idempotencia = chaveIdempotencia(chave);
        var pedido = new PedidoPagamento(centavos(corpo.valor()), corpo.referenciaExterna());
        var pagamento = pagamentos.criar(conta(principal), idempotencia, pedido);
        return ResponseEntity.status(HttpStatus.ACCEPTED).location(URI.create("/v1/pagamentos/" + pagamento.id()))
                .cacheControl(CacheControl.noStore()).body(Resposta.de(pagamento));
    }

    @GetMapping("/v1/pagamentos/{id}")
    ResponseEntity<Resposta> buscar(@PathVariable UUID id, Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Resposta.de(pagamentos.buscar(conta(principal), id)));
    }

    /** Estorno total, sem corpo: repetir devolve o mesmo resultado (idempotente pela situação). */
    @PostMapping("/v1/pagamentos/{id}/estorno")
    ResponseEntity<Resposta> estornar(@PathVariable UUID id, Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Resposta.de(pagamentos.estornar(conta(principal), id)));
    }

    private static UUID conta(Principal principal) {
        var id = ContaDemoPrincipal.idDaConta(principal);
        if (id == null) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED); }
        return id;
    }

    private static ChaveIdempotencia chaveIdempotencia(String valor) {
        try {
            return new ChaveIdempotencia(valor);
        } catch (IllegalArgumentException formatoInvalido) {
            throw new RequisicaoPagamentoInvalidaException(formatoInvalido.getMessage());
        }
    }

    /** Só inteiro JSON: 50.5, 5000.0, "5000" e true são recusados em vez de arredondados ou convertidos. */
    private static long centavos(JsonNode valor) {
        if (valor == null || !valor.isIntegralNumber() || !valor.canConvertToLong()) {
            throw new RequisicaoPagamentoInvalidaException("valor deve ser um número inteiro de centavos");
        }
        return valor.longValue();
    }

    record Pedido(JsonNode valor, String referenciaExterna) {
        @JsonAnySetter
        void rejeitarExtra(String campo, Object valor) {
            throw new RequisicaoPagamentoInvalidaException("Informe somente valor e referenciaExterna.");
        }
    }

    record Resposta(UUID id, String status, long valor, String moeda, String referenciaExterna, Instant criadoEm,
                    Instant decididoEm, Instant estornadoEm) {
        static Resposta de(Pagamento pagamento) {
            var pedido = pagamento.pedido();
            return new Resposta(pagamento.id(), pagamento.situacao().name(), pedido.valorCentavos(), "BRL",
                    pedido.referenciaExterna(), pagamento.criadoEm(), pagamento.decididoEm(), pagamento.estornadoEm());
        }
    }
}
