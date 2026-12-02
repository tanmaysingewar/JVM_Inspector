package com.jvminspector.cli;

import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Spec;
import com.jvminspector.connection.JVMConnectionManager;
import com.sun.tools.attach.AttachNotSupportedException;
import java.util.concurrent.TimeUnit;
import com.jvminspector.monitoring.MetricsCollector;
import com.jvminspector.monitoring.CpuUsageCalculator;

import com.jvminspector.terminal.MetricsRenderer;
import com.jvminspector.monitoring.MonitoringService;
import java.util.concurrent.CountDownLatch;
import java.time.Duration;

import java.io.IOException;

import java.util.concurrent.Callable;

@Command(
        name = "monitor",
        description = "Monitor a local JVM by process ID.",
        mixinStandardHelpOptions = true
)
public class MonitorCommand implements Callable<Integer> {

    @Spec
    private CommandSpec spec;

    @Option(
            names = "--pid",
            required = true,
            description = "Process ID of the target JVM."
    )
    private long pid;

    @Option(
            names = "--interval",
            defaultValue = "2s",
            converter = DurationConverter.class,
            description = "Sampling interval: 500ms, 2s, or 1m. Default: ${DEFAULT-VALUE}."
    )
    private Duration interval;

    @Override
    public Integer call() {
        if (pid <= 0) {
            throw new ParameterException(
                    spec.commandLine(),
                    "--pid must be a positive number."
            );
        }

        var target = ProcessHandle.of(pid);

        if (target.isEmpty() || !target.get().isAlive()) {
            spec.commandLine().getErr()
                    .println("ERROR: Process " + pid + " is not running.");
            return 3;
        }

        var monitoringThread = Thread.currentThread();
        var cleanupFinished = new CountDownLatch(1);
        var runtime = Runtime.getRuntime();

        var shutdownHook = new Thread(() -> {
            monitoringThread.interrupt();

            try {
                cleanupFinished.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }, "jvminspect-shutdown");

        runtime.addShutdownHook(shutdownHook);

        try {
            try (var connection = new JVMConnectionManager().connect(pid)) {
                var collector = new MetricsCollector(
                        connection.getMBeanServerConnection()
                );

                var service = new MonitoringService(
                        collector,
                        new CpuUsageCalculator(),
                        new MetricsRenderer()
                );

                var out = spec.commandLine().getOut();
                out.println("Connected to JVM " + pid);
                out.flush();

                service.run(interval, out);

                return 0;
            } catch (AttachNotSupportedException exception) {
                spec.commandLine().getErr().println(
                        "ERROR: JVM attachment is unsupported or disabled "
                                + "for process " + pid
                );
                return 3;
            } catch (IOException exception) {
                spec.commandLine().getErr().println(
                        "ERROR: Unable to establish or use the JMX connection "
                                + "to JVM " + pid
                                + ". The process may have exited "
                                + "or access may be restricted."
                );
                return 3;
            } catch (SecurityException exception) {
                spec.commandLine().getErr().println(
                        "ERROR: Permission denied when accessing JVM " + pid
                );
                return 5;
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();

                spec.commandLine().getErr()
                        .println("Monitoring interrupted.");

                return 1;
            }
        } finally {
            cleanupFinished.countDown();

            try {
                runtime.removeShutdownHook(shutdownHook);
            } catch (IllegalStateException exception) {
                // JVM shutdown has already started.
            }
        }
    }
}