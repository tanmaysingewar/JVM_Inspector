package com.jvminspector.connection;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.rmi.server.RMISocketFactory;

/** Routes the standard local JMX agent's RMI sockets through IPv4 loopback. */
final class LoopbackRmiSocketFactory extends RMISocketFactory {
    private static final int CONNECT_TIMEOUT_MILLIS = 5_000;

    static synchronized void install() throws IOException {
        var current = RMISocketFactory.getSocketFactory();
        if (current instanceof LoopbackRmiSocketFactory) return;
        if (current != null) {
            throw new IOException("Cannot enable local-only JMX: an RMI socket factory is already installed.");
        }
        RMISocketFactory.setSocketFactory(new LoopbackRmiSocketFactory());
    }

    private static InetAddress loopback() throws IOException {
        // A numeric address avoids hostname/DNS lookup and Wi-Fi interface selection.
        return InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
    }

    @Override
    public Socket createSocket(String advertisedHost, int port) throws IOException {
        // The PID is local, but an RMI stub may advertise a Wi-Fi address cached by
        // the target JVM. Keep its port and reach that same local JVM via loopback.
        var socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(loopback(), port), CONNECT_TIMEOUT_MILLIS);
            return socket;
        } catch (IOException | RuntimeException exception) {
            try {
                socket.close();
            } catch (IOException cleanup) {
                exception.addSuppressed(cleanup);
            }
            throw exception;
        }
    }

    @Override
    public ServerSocket createServerSocket(int port) throws IOException {
        return new ServerSocket(port, 0, loopback());
    }
}
