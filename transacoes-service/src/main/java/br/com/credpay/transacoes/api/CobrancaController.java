package br.com.credpay.transacoes.api;

import br.com.credpay.transacoes.application.Cobrancas;
import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.PedidoCobranca;
import br.com.credpay.transacoes.domain.SituacaoCobranca;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("sessao-demo")
class CobrancaController {
    private final Cobrancas cobrancas;

    CobrancaController(Cobrancas cobrancas) { this.cobrancas = cobrancas; }

    /** Rota literal: o Spring a prefere ao padrão /cobrancas/{id}. */
    @GetMapping("/cobrancas/resumo")
    ResponseEntity<Cobrancas.Resumo> resumo(@RequestHeader(name = "X-CredPay-Conta", required = false) UUID esperada,
            Principal principal, HttpServletRequest http) {
        var contaId = conta(principal, esperada);
        if (http.getQueryString() != null) { throw new RequisicaoCobrancaInvalidaException(); }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cobrancas.resumo(contaId));
    }

    @GetMapping("/cobrancas/{id}")
    ResponseEntity<Cobrancas.Resultado> buscar(@PathVariable String id,
            @RequestHeader(name = "X-CredPay-Conta", required = false) UUID esperada,
            Principal principal, HttpServletRequest http) {
        var contaId = conta(principal, esperada);
        if (http.getQueryString() != null) { throw new RequisicaoCobrancaInvalidaException(); }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cobrancas.buscar(contaId, uuid(id)));
    }

    @GetMapping("/cobrancas")
    ResponseEntity<Cobrancas.Pagina> listar(@RequestParam MultiValueMap<String, String> parametros,
            @RequestHeader(name = "X-CredPay-Conta", required = false) UUID esperada, Principal principal) {
        var contaId = conta(principal, esperada);
        var permitidos = Set.of("limite", "apos", "situacao");
        if (parametros.entrySet().stream().anyMatch(entrada ->
                !permitidos.contains(entrada.getKey()) || entrada.getValue().size() != 1)) {
            throw new RequisicaoCobrancaInvalidaException();
        }
        var limite = parametros.getFirst("limite");
        if (limite != null && !limite.matches("(?:[1-9]|1[0-9]|20)")) {
            throw new RequisicaoCobrancaInvalidaException();
        }
        SituacaoCobranca situacao;
        try {
            situacao = parametros.containsKey("situacao")
                    ? SituacaoCobranca.valueOf(parametros.getFirst("situacao")) : SituacaoCobranca.ABERTA;
        } catch (IllegalArgumentException exception) {
            throw new RequisicaoCobrancaInvalidaException();
        }
        var apos = parametros.containsKey("apos") ? uuid(parametros.getFirst("apos")) : null;
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(cobrancas.listar(contaId, limite == null ? 20 : Integer.parseInt(limite), apos, situacao));
    }

    private UUID conta(Principal principal, UUID esperada) {
        var id = ContaDemoPrincipal.idDaConta(principal);
        if (id == null || (esperada != null && !esperada.equals(id))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return id;
    }

    @PostMapping(path = "/cobrancas/{id}/recebimento", consumes = "application/json")
    ResponseEntity<Cobrancas.Resultado> registrarRecebimento(@PathVariable String id,
            @RequestBody RecebimentoPedido request,
            @RequestHeader(name = "X-CredPay-Conta", required = false) UUID esperada,
            Principal principal, HttpServletRequest http) {
        var contaId = conta(principal, esperada);
        if (http.getQueryString() != null) { throw new RequisicaoCobrancaInvalidaException(); }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(cobrancas.registrarRecebimento(contaId, uuid(id), data(request.dataRecebimento())));
    }

    /** Corpo {} explícito: mantém POST com JSON como as demais escritas e não aceita campos escolhidos pelo cliente. */
    @PostMapping(path = "/cobrancas/{id}/cancelamento", consumes = "application/json")
    ResponseEntity<Cobrancas.Resultado> cancelar(@PathVariable String id, @RequestBody CancelamentoPedido request,
            @RequestHeader(name = "X-CredPay-Conta", required = false) UUID esperada,
            Principal principal, HttpServletRequest http) {
        var contaId = conta(principal, esperada);
        if (http.getQueryString() != null || request == null) { throw new RequisicaoCobrancaInvalidaException(); }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cobrancas.cancelar(contaId, uuid(id)));
    }

    /** O cliente não faz parte do corpo: a alteração mantém o devedor original da cobrança. */
    @PostMapping(path = "/cobrancas/{id}/alteracao", consumes = "application/json")
    ResponseEntity<Cobrancas.Resultado> alterar(@PathVariable String id, @RequestBody AlteracaoPedido request,
            @RequestHeader(name = "X-CredPay-Conta", required = false) UUID esperada,
            Principal principal, HttpServletRequest http) {
        var contaId = conta(principal, esperada);
        if (http.getQueryString() != null || request == null || request.descricao() == null || request.valor() == null) {
            throw new RequisicaoCobrancaInvalidaException();
        }
        var cobrancaId = uuid(id);
        var alteracao = new Cobrancas.Alteracao(request.descricao(), request.valor(), data(request.vencimento()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cobrancas.alterar(contaId, cobrancaId, alteracao));
    }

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

    record AlteracaoPedido(String descricao, BigDecimal valor, String vencimento) {
        @JsonAnySetter
        void rejeitarExtra(String campo, Object valor) { throw new RequisicaoCobrancaInvalidaException(); }

        @Override
        public String toString() { return "AlteracaoCobranca[redigido]"; }
    }

    record CancelamentoPedido() {
        @JsonAnySetter
        void rejeitarExtra(String campo, Object valor) { throw new RequisicaoCobrancaInvalidaException(); }
    }

    record RecebimentoPedido(String dataRecebimento) {
        @JsonAnySetter
        void rejeitarExtra(String campo, Object valor) { throw new RequisicaoCobrancaInvalidaException(); }

        @Override
        public String toString() { return "PedidoRecebimento[redigido]"; }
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
