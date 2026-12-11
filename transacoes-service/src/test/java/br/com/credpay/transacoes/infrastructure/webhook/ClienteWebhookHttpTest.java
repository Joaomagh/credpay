package br.com.credpay.transacoes.infrastructure.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import br.com.credpay.transacoes.application.EnvioWebhook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClienteWebhookHttpTest {

    private static final UUID ENTREGA = UUID.fromString("5f0c2a8e-2a35-4d3c-9b0e-1c9f5a3b7d21");
    private ServerSocket servidor;
    private Thread atendente;
    private final AtomicInteger recebidas = new AtomicInteger();
    private final Map<String, String> ultimo = new ConcurrentHashMap<>();

    /** Servidor HTTP mínimo em loopback: lê a requisição e responde conforme o caminho. */
    @BeforeEach
    void subir() throws IOException {
        servidor = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
        atendente = Thread.ofVirtual().start(() -> {
            while (!servidor.isClosed()) {
                try (Socket conexao = servidor.accept()) {
                    atender(conexao);
                } catch (IOException encerrado) {
                    return;
                }
            }
        });
    }

    private void atender(Socket conexao) throws IOException {
        var leitor = new BufferedReader(new InputStreamReader(conexao.getInputStream(), StandardCharsets.UTF_8));
        var linha = leitor.readLine();
        if (linha == null) { return; }
        recebidas.incrementAndGet();
        var partes = linha.split(" ");
        ultimo.put("metodo", partes[0]);
        int tamanho = 0;
        for (var cabecalho = leitor.readLine(); cabecalho != null && !cabecalho.isEmpty(); cabecalho = leitor.readLine()) {
            var separador = cabecalho.indexOf(':');
            var nome = cabecalho.substring(0, separador).trim().toLowerCase(Locale.ROOT);
            var valor = cabecalho.substring(separador + 1).trim();
            ultimo.put(nome, valor);
            if (nome.equals("content-length")) { tamanho = Integer.parseInt(valor); }
        }
        var corpo = new char[tamanho];
        int lidos = 0;
        while (lidos < tamanho) { lidos += leitor.read(corpo, lidos, tamanho - lidos); }
        ultimo.put("corpo", new String(corpo));
        OutputStream saida = conexao.getOutputStream();
        switch (partes[1]) {
            case "/redireciona" -> saida.write("HTTP/1.1 302 Found\r\nLocation: /ok\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
            case "/lento" -> {
                try { Thread.sleep(2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                saida.write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            }
            default -> saida.write("HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        }
        saida.flush();
    }

    @AfterEach
    void descer() throws Exception {
        servidor.close();
        atendente.join(3000);
    }

    private String url(String host, String caminho) { return "http://" + host + ":" + servidor.getLocalPort() + caminho; }

    private static EnvioWebhook envio(String url) {
        return new EnvioWebhook(url, "pagamento.aprovado", ENTREGA, "t=1,v1=ab", "{\"evento\":\"pagamento.aprovado\"}");
    }

    @Test
    void semPermissaoDeRedeLocalNaoConectaEmEnderecoInterno() {
        var cliente = new ClienteWebhookHttp(false, Duration.ofSeconds(2));

        assertThat(cliente.enviar(envio(url("127.0.0.1", "/ok")))).isZero();
        assertThat(cliente.enviar(envio(url("localhost", "/ok")))).isZero();
        assertThat(recebidas).hasValue(0);
    }

    @Test
    void enviaPostJsonComCabecalhosAssinadosEDevolveOStatus() {
        var cliente = new ClienteWebhookHttp(true, Duration.ofSeconds(2));

        assertThat(cliente.enviar(envio(url("127.0.0.1", "/ok")))).isEqualTo(204);

        assertThat(ultimo).containsEntry("metodo", "POST").containsEntry("credpay-evento", "pagamento.aprovado")
                .containsEntry("credpay-entrega", ENTREGA.toString()).containsEntry("credpay-assinatura", "t=1,v1=ab")
                .containsEntry("corpo", "{\"evento\":\"pagamento.aprovado\"}").doesNotContainKey("cookie");
        assertThat(ultimo.get("content-type")).startsWith("application/json");
    }

    @Test
    void naoSegueRedirecionamento() {
        var cliente = new ClienteWebhookHttp(true, Duration.ofSeconds(2));

        assertThat(cliente.enviar(envio(url("127.0.0.1", "/redireciona")))).isEqualTo(302);
        assertThat(recebidas).hasValue(1);
    }

    @Test
    void tempoEsgotadoContaComoSemResposta() {
        var cliente = new ClienteWebhookHttp(true, Duration.ofMillis(300));

        assertThat(cliente.enviar(envio(url("127.0.0.1", "/lento")))).isZero();
    }
}
