package io.github.connellite.proxy.proxy.outbound.socket;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import javax.net.SocketFactory;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

import static org.assertj.core.api.Assertions.assertThat;

class OutboundSocketFactoryTest {

    @Test
    void plainAndTlsFactoriesConnectByNameAndAddress() throws Exception {
        SocketFactory plain = new OutboundSocketFactory();
        SocketFactory tls = new OutboundSslSocketFactory((SSLSocketFactory) SSLSocketFactory.getDefault());
        InetAddress local = InetAddress.getByName("localhost");
        try (ServerSocket listener = new ServerSocket(0, 4, local)) {
            listener.setSoTimeout(3000);
            int port = listener.getLocalPort();
            for (SocketFactory factory : new SocketFactory[]{plain, tls}) {
                for (boolean byName : new boolean[]{true, false}) {
                    try (Socket client = byName ? factory.createSocket("localhost", port)
                            : factory.createSocket(local, port);
                         Socket peer = listener.accept()) {
                        assertThat(client.getRemoteSocketAddress()).isEqualTo(peer.getLocalSocketAddress());
                        assertThat(client instanceof SSLSocket).isEqualTo(factory == tls);
                    }
                }
            }
        }
    }
}
