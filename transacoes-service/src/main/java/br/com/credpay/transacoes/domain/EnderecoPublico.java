package br.com.credpay.transacoes.domain;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;

/** Endereços para onde um webhook pode ir: nada de loopback, rede privada, link-local (metadados de nuvem) etc. */
public final class EnderecoPublico {
    private EnderecoPublico() { }

    public static boolean permitido(InetAddress endereco) {
        if (endereco.isAnyLocalAddress() || endereco.isLoopbackAddress() || endereco.isLinkLocalAddress()
                || endereco.isSiteLocalAddress() || endereco.isMulticastAddress()) {
            return false;
        }
        var b = endereco.getAddress();
        if (endereco instanceof Inet4Address) {
            int a0 = b[0] & 0xff;
            int a1 = b[1] & 0xff;
            int a2 = b[2] & 0xff;
            return a0 != 0                                   // 0.0.0.0/8
                    && !(a0 == 100 && (a1 & 0xc0) == 64)     // 100.64.0.0/10 (CGNAT)
                    && !(a0 == 192 && a1 == 0 && a2 == 0)    // 192.0.0.0/24
                    && !(a0 == 198 && (a1 & 0xfe) == 18)     // 198.18.0.0/15
                    && a0 < 240;                             // 240.0.0.0/4 e broadcast
        }
        if (endereco instanceof Inet6Address) {
            return (b[0] & 0xfe) != 0xfc;                    // fc00::/7 (ULA)
        }
        return false;
    }
}
