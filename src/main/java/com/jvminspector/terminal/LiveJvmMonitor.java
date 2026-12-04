package com.jvminspector.terminal;

import com.jvminspector.connection.JVMConnectionManager;
import com.jvminspector.monitoring.CpuUsageCalculator;
import com.jvminspector.monitoring.JVMMetrics;
import com.jvminspector.monitoring.MetricsCollector;
import com.sun.tools.attach.AttachNotSupportedException;
import java.lang.management.ThreadInfo;

import java.io.IOException;
import java.time.LocalTime;
import java.util.OptionalDouble;
import java.util.List;

/** Keeps attach/JMX work off the keyboard and rendering thread. */
public final class LiveJvmMonitor implements AutoCloseable {
    public record State(
            JVMMetrics metrics,
            OptionalDouble cpu,
            LocalTime updatedAt,
            String error,
            List<MetricHistory.Sample> history,
            List<ThreadInfo> threadDetails
    ) {
        public State {
            history = List.copyOf(history);
            threadDetails = List.copyOf(threadDetails);
        }

        public State(
                JVMMetrics metrics,
                OptionalDouble cpu,
                LocalTime updatedAt,
                String error
        ) {
            this(
                    metrics,
                    cpu,
                    updatedAt,
                    error,
                    metrics == null
                            ? List.of()
                            : MetricHistory.append(List.of(), metrics, cpu),
                    List.of()
            );
        }

        public boolean connecting() {
            return metrics == null && error == null;
        }
    }

    private volatile State state = new State(null, OptionalDouble.empty(), null, null);
    private volatile boolean running = true;
    private final Thread worker;

    public LiveJvmMonitor(long pid) {
        worker = Thread.ofPlatform().daemon().name("jvminspect-sampler-" + pid).start(() -> sample(pid));
    }

    public State state() { return state; }

    private void sample(long pid) {
        if (ProcessHandle.of(pid).filter(ProcessHandle::isAlive).isEmpty()) {
            fail("This JVM has stopped. Go back and choose another process.");
            return;
        }
        try (var connection = new JVMConnectionManager().connect(pid)) {
            var collector = new MetricsCollector(connection.getMBeanServerConnection());
            var calculator = new CpuUsageCalculator();
            JVMMetrics previous = null;
            while (running) {
                var current = collector.collect();
                var threadDetails = collector.collectThreadDetails();

                var cpu = previous == null
                        ? OptionalDouble.empty()
                        : calculator.calculate(previous, current);

                state = new State(
                        current,
                        cpu,
                        LocalTime.now(),
                        null,
                        MetricHistory.append(state.history(), current, cpu),
                        threadDetails
                );

                previous = current;
                Thread.sleep(1000);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (AttachNotSupportedException exception) {
            connectionFailure(pid, "Attachment is disabled or unsupported for this JVM. Choose another process.");
        } catch (SecurityException exception) {
            fail("Access denied. Choose a JVM owned by your user.");
        } catch (IOException exception) {
            connectionFailure(pid, "Connection lost or unavailable. The JVM may have stopped or restricted access.");
        } catch (RuntimeException exception) {
            fail("Metrics are unavailable for this JVM. Go back and choose another process.");
        }
    }

    private void connectionFailure(long pid, String fallback) {
        fail(ProcessHandle.of(pid).filter(ProcessHandle::isAlive).isEmpty()
                ? "This JVM has stopped. Go back and choose another process."
                : fallback);
    }

    private void fail(String message) {
        if (running) {
            var last = state;

            state = new State(
                    last.metrics(),
                    last.cpu(),
                    last.updatedAt(),
                    message,
                    last.history(),
                    last.threadDetails()
            );
        }
    }

    @Override
    public void close() {
        running = false;
        worker.interrupt();
        // The daemon worker owns and closes its JMX connection in try-with-resources.
    }
}
