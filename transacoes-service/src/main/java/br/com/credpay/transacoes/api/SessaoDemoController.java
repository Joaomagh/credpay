package br.com.credpay.transacoes.api;

import java.security.Principal;
import java.time.Duration;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Profile("sessao-demo")
@RestController
@RequestMapping("/auth")
class SessaoDemoController {

    private final ObjectProvider<ClientRegistrationRepository> registros;
    private final Demonstracao demonstracao;

    SessaoDemoController(ObjectProvider<ClientRegistrationRepository> registros, Environment ambiente) {
        this.registros = registros;
        this.demonstracao = Demonstracao.de(ambiente);
    }

    @GetMapping("/metodos")
    Metodos metodos() { return new Metodos(registros.getIfAvailable() != null, demonstracao); }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Metodos(boolean google, Demonstracao demonstracao) { }

    /** Limites e retenção da demo pública; ausente quando a API não aplica as três regras. */
    record Demonstracao(int clientes, int cobrancas, long inatividadeDias) {
        static Demonstracao de(Environment ambiente) {
            var clientes = ambiente.getProperty("credpay.demo.cotas.clientes", Integer.class);
            var cobrancas = ambiente.getProperty("credpay.demo.cotas.cobrancas", Integer.class);
            var inatividade = ambiente.getProperty("credpay.demo.expurgo.inatividade", Duration.class);
            return clientes == null || cobrancas == null || inatividade == null ? null
                    : new Demonstracao(clientes, cobrancas, inatividade.toDays());
        }
    }

    @GetMapping("/csrf")
    CsrfToken csrf(CsrfToken token) {
        return token;
    }

    @GetMapping("/sessao")
    Sessao sessao(Principal principal, CsrfToken csrf) {
        return new Sessao(ContaDemoPrincipal.idDaConta(principal), principal.getName(), csrf.getToken());
    }

    record Sessao(UUID id, String usuario, String csrf) {
    }
}
