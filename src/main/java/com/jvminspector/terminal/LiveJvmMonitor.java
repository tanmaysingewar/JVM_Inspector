package com.jvminspector.terminal;

import com.jvminspector.monitoring.MetricHistory;

import com.jvminspector.monitoring.JVMMetrics;
import com.jvminspector.monitoring.MonitoringSession;
import com.sun.tools.attach.AttachNotSupportedException;

import java.io.IOException;
import java.lang.management.ThreadInfo;
import java.time.LocalTime;
import java.util.List;
import java.util.OptionalDouble;

/** Keeps attach/JMX work off the keyboard and rendering thread. */
public final class LiveJvmMonitor implements AutoCloseable {
    public record State(
            JVMMetrics metrics,
            OptionalDouble cpu,
            LocalTime updatedAt,
            String error,
            List<MetricHistory.Sample> history,
            List<ThreadInfo> threadDetails) {
        public State {
            history = List.copyOf(history);
            threadDetails = List.copyOf(threadDetails);
        }

        public State(JVMMetrics metrics, OptionalDouble cpu, LocalTime updatedAt, String error) {
            this(
                    metrics,
                    cpu,
                    updatedAt,
                    error,
                    metrics == null ? List.of() : MetricHistory.append(List.of(), metrics, cpu),
                    List.of());
        }

        public boolean connecting() {
            return metrics == null && error == null;
        }
    }

    private volatile State state = new State(null, OptionalDouble.empty(), null, null);

    record Frame(State state, Diagnostics.Data data) {}

    private volatile Frame frame = new Frame(state, null);
    private volatile Diagnostics.Request request = new Diagnostics.Request(1, 0, null, 0);

    Frame frame() {
        return frame;
    }

    void request(Diagnostics.Request value) {
        request = value;
    }

    private volatile boolean running = true;
    private final Thread worker;

    public LiveJvmMonitor(long pid) {
        worker =
                Thread.ofPlatform()
                        .daemon()
                        .name("jvminspect-sampler-" + pid)
                        .start(() -> sample(pid));
    }

    public State state() {
        return state;
    }

    private void sample(long pid) {
        if (ProcessHandle.of(pid).filter(ProcessHandle::isAlive).isEmpty()) {
            fail("This JVM has stopped. Go back and choose another process.");
            return;
        }
        try (var session = MonitoringSession.open(pid);
                var diagnostics = new Diagnostics(session.server())) {
            while (running) {
                var current = session.collect();
                var selection = request;
                List<ThreadInfo> threadDetails =
                        selection.tab() == 1 || selection.tab() == 3
                                ? session.collectThreadDetails()
                                : List.of();
                var data = diagnostics.sample(selection, threadDetails);

                var cpu = session.calculateCpu(current);

                state =
                        new State(
                                current,
                                cpu,
                                LocalTime.now(),
                                null,
                                MetricHistory.append(state.history(), current, cpu),
                                threadDetails);

                frame = new Frame(state, data);
                Thread.sleep(1000);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (AttachNotSupportedException exception) {
            connectionFailure(
                    pid,
                    "Attachment is disabled or unsupported for this JVM. Choose another process.");
        } catch (SecurityException exception) {
            fail("Access denied. Choose a JVM owned by your user.");
        } catch (IOException exception) {
            connectionFailure(
                    pid,
                    "Connection lost or unavailable. The JVM may have stopped or restricted"
                        + " access.");
        } catch (RuntimeException exception) {
            fail("Metrics are unavailable for this JVM. Go back and choose another process.");
        }
    }

    private void connectionFailure(long pid, String fallback) {
        fail(
                ProcessHandle.of(pid).filter(ProcessHandle::isAlive).isEmpty()
                        ? "This JVM has stopped. Go back and choose another process."
                        : fallback);
    }

    private void fail(String message) {
        if (running) {
            var last = state;

            state =
                    new State(
                            last.metrics(),
                            last.cpu(),
                            last.updatedAt(),
                            message,
                            last.history(),
                            last.threadDetails());
            frame = new Frame(state, null);
        }
    }

    @Override
    public void close() {
        running = false;
        worker.interrupt();
        try {
            worker.join(2000);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        // The daemon worker owns and closes its JMX connection in try-with-resources.
    }
}
