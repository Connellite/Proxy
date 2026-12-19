package io.github.connellite.proxy.proxy.outbound.socket;

import io.github.connellite.proxy.proxy.outbound.OutboundRoute;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import javax.net.ssl.SSLSocketFactory;

/**
 * LDAPS sockets. {@link #createSocket()} fails on purpose so UnboundID uses
 * {@link #createSocket(InetAddress, int)}, which pins the TCP socket before the TLS wrapper.
 */
public final class OutboundSslSocketFactory extends SSLSocketFactory {

    private final SSLSocketFactory delegate;

    public OutboundSslSocketFactory(SSLSocketFactory delegate) {
        this.delegate = delegate;
    }

    @Override
    public String[] getDefaultCipherSuites() {
        return delegate.getDefaultCipherSuites();
    }

    @Override
    public String[] getSupportedCipherSuites() {
        return delegate.getSupportedCipherSuites();
    }

    @Override
    public Socket createSocket(Socket socket, String host, int port, boolean autoClose) throws IOException {
        return delegate.createSocket(socket, host, port, autoClose);
    }

    @Override
    public Socket createSocket() throws IOException {
        throw new SocketException("unconnected");
    }

    @Override
    public Socket createSocket(String host, int port) throws IOException {
        InetSocketAddress resolved = OutboundRoute.resolveNow(host, port);
        return createSocket(resolved.getAddress(), port);
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException {
        return createSocket(host, port);
    }

    @Override
    public Socket createSocket(InetAddress address, int port) throws IOException {
        Socket plain = new OutboundPlainSocket();
        plain.connect(new InetSocketAddress(address, port));
        return delegate.createSocket(plain, address.getHostAddress(), port, true);
    }

    @Override
    public Socket createSocket(InetAddress address, int port, InetAddress local, int localPort) throws IOException {
        return createSocket(address, port);
    }
}
