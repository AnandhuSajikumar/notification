package com.nodev.notification.bl.sender.smtp;

import javax.net.SocketFactory;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;

/**
 * Makes Jakarta Mail connect to an address that was ALREADY validated, whatever the host name resolves
 * to now (protection against DNS rebinding).
 *
 * How it works, from reading the Angus Mail 2.0.3 source (SocketFetcher) and checking the behaviour on
 * the JDK: for a plain SocketFactory, Angus calls createSocket() and then connect(new InetSocketAddress(
 * host, port), timeout). The socket returned here ignores the address in that call and connects to the
 * pinned one. Angus then wraps the SAME socket for TLS with the ORIGINAL host name, so SNI and the
 * certificate's host name check (checkserveridentity) still use the name the tenant configured. Nothing
 * about TLS verification is weakened.
 *
 * Two things this relies on, and the caller must keep:
 *  - mail.smtp.socketFactory.fallback MUST be false. Angus defaults it to true, which silently retries
 *    with an ordinary, un-pinned connection when this one fails: a bypass.
 *  - This must NOT be an SSLSocketFactory, or Angus would stop using it for the TCP connection.
 *
 * The InetSocketAddress Angus builds still performs one more lookup of the host name; its answer is
 * ignored here.
 */
final class PinnedSocketFactory extends SocketFactory {

    private final InetAddress pinned;

    PinnedSocketFactory(InetAddress pinned) {
        this.pinned = pinned;
    }

    @Override
    public Socket createSocket() {
        return new PinnedSocket(pinned);
    }

    // The other overloads would resolve a name themselves, which would bypass the pin: refuse them.
    @Override
    public Socket createSocket(String host, int port) {
        throw new UnsupportedOperationException("Only unconnected pinned sockets are supported");
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress localHost, int localPort) {
        throw new UnsupportedOperationException("Only unconnected pinned sockets are supported");
    }

    @Override
    public Socket createSocket(InetAddress host, int port) {
        throw new UnsupportedOperationException("Only unconnected pinned sockets are supported");
    }

    @Override
    public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) {
        throw new UnsupportedOperationException("Only unconnected pinned sockets are supported");
    }

    private static final class PinnedSocket extends Socket {

        private final InetAddress pinned;

        PinnedSocket(InetAddress pinned) {
            this.pinned = pinned;
        }

        @Override
        public void connect(SocketAddress endpoint) throws IOException {
            connect(endpoint, 0);
        }

        @Override
        public void connect(SocketAddress endpoint, int timeout) throws IOException {
            if (!(endpoint instanceof InetSocketAddress requested)) {
                throw new IllegalArgumentException("Unsupported address type");
            }
            super.connect(new InetSocketAddress(pinned, requested.getPort()), timeout);
        }
    }
}
