package com.jvminspector.connection;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.ServerSocket;

import static org.junit.jupiter.api.Assertions.*;

class LoopbackRmiSocketFactoryTest {
    @Test
    void ignoresAdvertisedHostAndConnectsToLocalListenerWithoutDns() throws Exception {
        var factory = new LoopbackRmiSocketFactory();
        var loopback = InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
        try (var server = new ServerSocket(0, 1, loopback)) {
            server.setSoTimeout(2000);
            // This name must not be resolved or contacted.
            try (var client = factory.createSocket("not-a-real-host.invalid", server.getLocalPort());
                 var accepted = server.accept()) {
                assertTrue(client.getInetAddress().isLoopbackAddress());
                assertTrue(accepted.getInetAddress().isLoopbackAddress());
                assertEquals(server.getLocalPort(), client.getPort());
            }
        }
    }

    @Test
    void serverSocketsBindOnlyToLoopback() throws Exception {
        try (var server = new LoopbackRmiSocketFactory().createServerSocket(0)) {
            assertTrue(server.getInetAddress().isLoopbackAddress());
            assertFalse(server.getInetAddress().isAnyLocalAddress());
        }
    }
}
