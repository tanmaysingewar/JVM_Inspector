package com.jvminspector.monitoring;

import com.jvminspector.connection.JVMConnectionManager;
import com.sun.tools.attach.AttachNotSupportedException;

import java.io.IOException;
import java.lang.management.ThreadInfo;
import java.util.List;
import java.util.OptionalDouble;

import javax.management.MBeanServerConnection;
import javax.management.remote.JMXConnector;

/** Owns a target JVM connection and the previous CPU sample for one monitoring session. */
public final class MonitoringSession implements AutoCloseable {
    private final JMXConnector connection;
    private final MBeanServerConnection server;
    private final MetricsCollector collector;
    private final CpuUsageCalculator calculator = new CpuUsageCalculator();
    private JVMMetrics previous;

    private MonitoringSession(JMXConnector connection) throws IOException {
        this.connection = connection;
        server = connection.getMBeanServerConnection();
        collector = new MetricsCollector(server);
    }

    public static MonitoringSession open(long pid) throws IOException, AttachNotSupportedException {
        var connection = new JVMConnectionManager().connect(pid);
        try {
            return new MonitoringSession(connection);
        } catch (IOException | RuntimeException | Error failure) {
            try {
                connection.close();
            } catch (IOException | RuntimeException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    public MBeanServerConnection server() {
        return server;
    }

    public JVMMetrics collect() throws IOException {
        return collector.collect();
    }

    public List<ThreadInfo> collectThreadDetails() {
        return collector.collectThreadDetails();
    }

    public OptionalDouble calculateCpu(JVMMetrics current) {
        var cpu = previous == null
                ? OptionalDouble.empty()
                : calculator.calculate(previous, current);
        previous = current;
        return cpu;
    }

    @Override
    public void close() throws IOException {
        connection.close();
    }
}
