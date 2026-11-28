package br.com.credpay.transacoes.api;

import br.com.credpay.transacoes.application.Cobrancas;
import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.PedidoCobranca;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("sessao-demo")
class CobrancaController {
    private final Cobrancas cobrancas;

    CobrancaController(Cobrancas cobrancas) { this.cobrancas = cobrancas; }

    @PostMapping(path = "/cobrancas", consumes = "application/json")
    ResponseEntity<Resposta> criar(@RequestBody Pedido request,
            @RequestHeader("Idempotency-Key") String chave,
            @RequestHeader(name = "X-CredPay-Conta", required = false) UUID contaEsperada,
            Principal principal, HttpServletRequest http) {
        var conta = ContaDemoPrincipal.idDaConta(principal);
        if (conta == null || (contaEsperada != null && !conta.equals(contaEsperada))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        if (http.getQueryString() != null) { throw new RequisicaoCobrancaInvalidaException(); }
        if (request.descricao() == null || request.valor() == null || request.moeda() == null) {
            throw new RequisicaoCobrancaInvalidaException();
        }
        var pedido = new PedidoCobranca(uuid(request.clienteId()), request.descricao(), request.valor(),
                request.moeda(), data(request.vencimento()));
        var cobranca = cobrancas.criar(conta, uuid(chave), pedido);
        return ResponseEntity.created(URI.create("/cobrancas/" + cobranca.id()))
                .cacheControl(CacheControl.noStore()).body(Resposta.de(cobranca));
    }

    private UUID uuid(String valor) {
        if (valor == null) { throw new RequisicaoCobrancaInvalidaException(); }
        try {
            var id = UUID.fromString(valor);
            if (!id.toString().equalsIgnoreCase(valor)) { throw new RequisicaoCobrancaInvalidaException(); }
            return id;
        } catch (IllegalArgumentException exception) {
            throw new RequisicaoCobrancaInvalidaException();
        }
    }

    private LocalDate data(String valor) {
        if (valor == null || !valor.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new RequisicaoCobrancaInvalidaException();
        }
        try {
            var data = LocalDate.parse(valor);
            if (data.getYear() < 1) { throw new RequisicaoCobrancaInvalidaException(); }
            return data;
        } catch (DateTimeParseException exception) {
            throw new RequisicaoCobrancaInvalidaException();
        }
    }

    record Pedido(String clienteId, String descricao, BigDecimal valor, String moeda, String vencimento) {
        @JsonAnySetter
        void rejeitarExtra(String campo, Object valor) { throw new RequisicaoCobrancaInvalidaException(); }

        @Override
        public String toString() { return "PedidoCobranca[redigido]"; }
    }

    record Resposta(UUID id, UUID clienteId, String descricao, BigDecimal valor, String moeda,
                    LocalDate vencimento, Instant criadaEm) {
        static Resposta de(Cobranca cobranca) {
            var pedido = cobranca.pedido();
            return new Resposta(cobranca.id(), pedido.clienteId(), pedido.descricao(), pedido.valor(),
                    pedido.moeda(), pedido.vencimento(), cobranca.criadaEm());
        }
    }
}
