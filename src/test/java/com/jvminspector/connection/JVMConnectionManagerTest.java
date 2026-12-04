package com.jvminspector.connection;

import com.sun.tools.attach.VirtualMachine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.rmi.server.RMISocketFactory;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Child JVMs isolate RMI's process-wide, one-time socket factory setting. */
@Timeout(35)
class JVMConnectionManagerTest {
    @TempDir
    Path temp;

    @Test
    void connectsEvenWhenTargetAdvertisesAnUnassignedNonLoopbackAddress() throws Exception {
        verifyConnection("203.0.113.77");
    }

    @Test
    void connectsAndReconnectsWhenTargetAlreadyAdvertisesLoopback() throws Exception {
        verifyConnection("127.0.0.1");
    }

    private void verifyConnection(String advertisedHost) throws Exception {
        Path targetLog = temp.resolve("target.log");
        var target = javaProcess("-Djava.rmi.server.hostname=" + advertisedHost,
                Target.class.getName()).redirectErrorStream(true).redirectOutput(targetLog.toFile()).start();
        Process client = null;
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (System.nanoTime() < deadline && target.isAlive()
                    && !Files.readString(targetLog).contains("READY")) {
                Thread.sleep(20);
            }
            assertTrue(Files.readString(targetLog).contains("READY"), Files.readString(targetLog));
            Path clientLog = temp.resolve("client.log");
            client = javaProcess(Client.class.getName(), Long.toString(target.pid()), advertisedHost)
                    .redirectErrorStream(true).redirectOutput(clientLog.toFile()).start();
            assertTrue(client.waitFor(20, TimeUnit.SECONDS), "Client did not complete");
            String output = Files.readString(clientLog);
            assertEquals(0, client.exitValue(), output);
            assertTrue(output.contains("CONNECTED TWICE VIA LOOPBACK"), output);
            assertTrue(target.isAlive(), "Monitoring must leave the target running");
        } finally {
            stop(client);
            stop(target);
        }
    }

    @Test
    void refusesToSilentlyUseAnotherGlobalSocketFactory() throws Exception {
        Path log = temp.resolve("conflict.log");
        var client = javaProcess(ConflictingFactory.class.getName())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertTrue(client.waitFor(10, TimeUnit.SECONDS));
            assertEquals(0, client.exitValue(), Files.readString(log));
            assertTrue(Files.readString(log).contains("CONFLICT REJECTED"));
        } finally {
            stop(client);
        }
    }

    private ProcessBuilder javaProcess(String... arguments) {
        var command = new java.util.ArrayList<String>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.add("-cp");
        command.add(System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")));
        command.addAll(java.util.List.of(arguments));
        return new ProcessBuilder(command);
    }

    private static void stop(Process process) throws InterruptedException {
        if (process != null && process.isAlive()) {
            process.destroy();
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor(3, TimeUnit.SECONDS);
            }
        }
    }

    public static class Target {
        public static void main(String[] args) throws Exception {
            System.out.println("READY");
            System.out.flush();
            Thread.sleep(Long.MAX_VALUE);
        }
    }

    public static class Client {
        public static void main(String[] args) throws Exception {
            long pid = Long.parseLong(args[0]);
            for (int attempt = 0; attempt < 2; attempt++) {
                try (var connection = new JVMConnectionManager().connect(pid)) {
                    var runtime = ManagementFactory.newPlatformMXBeanProxy(
                            connection.getMBeanServerConnection(), ManagementFactory.RUNTIME_MXBEAN_NAME,
                            RuntimeMXBean.class);
                    if (runtime.getUptime() <= 0) throw new AssertionError("No remote uptime received");
                    if (runtime.getPid() != pid) throw new AssertionError("Connected to the wrong JVM");
                }
            }
            // Verify the regression setup: the target's serialized stub still advertises
            // the specified host. Successful reads therefore exercise our client routing.
            var vm = VirtualMachine.attach(args[0]);
            try {
                String address = vm.getAgentProperties().getProperty("com.sun.management.jmxremote.localConnectorAddress");
                String encoded = address.substring(address.indexOf("/stub/") + 6);
                String stub = new String(Base64.getDecoder().decode(encoded), StandardCharsets.ISO_8859_1);
                if (!stub.contains(args[1])) throw new AssertionError("Stub does not advertise expected host");
            } finally {
                vm.detach();
            }
            System.out.println("CONNECTED TWICE VIA LOOPBACK");
        }
    }

    public static class ConflictingFactory {
        public static void main(String[] args) throws Exception {
            RMISocketFactory.setSocketFactory(RMISocketFactory.getDefaultSocketFactory());
            try {
                LoopbackRmiSocketFactory.install();
                throw new AssertionError("Conflicting factory was accepted");
            } catch (java.io.IOException expected) {
                if (!expected.getMessage().contains("already installed")) throw expected;
                System.out.println("CONFLICT REJECTED");
            }
        }
    }
}
