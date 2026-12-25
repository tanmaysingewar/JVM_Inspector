package com.jvminspector.features.jfr;

import jdk.jfr.consumer.*;
import jdk.management.jfr.RemoteRecordingStream;

import java.time.*;
import java.util.*;

import javax.management.MBeanServerConnection;

/** One on-demand stream per target. Only compact values escape JFR callbacks. */
public final class FlightFeed implements AutoCloseable {
    public record Sample(long second, String type, long weight, List<String> path, String thread) {}

    public record Snapshot(
            List<Sample> samples,
            List<String> loads,
            List<String> compilations,
            String status,
            int seconds) {}

    private final Deque<Sample> samples = new ArrayDeque<>();
    private final Deque<String> loads = new ArrayDeque<>(), compilations = new ArrayDeque<>();
    private RemoteRecordingStream stream;
    public enum Mode { OFF, CLASSES, PROFILING }

    private Mode mode = Mode.OFF;
    private volatile String status = "";
    private long truncatedUntil, started;

    public void select(MBeanServerConnection server, Mode next) {
        if (mode == next) return;
        close();
        mode = next;
        if (next == Mode.OFF) return;
        try {
            var s = new RemoteRecordingStream(server);
            stream = s;
            s.setMaxAge(Duration.ofSeconds(35));
            s.setMaxSize(32 * 1024 * 1024);
            s.onError(e -> status = "JFR error: " + e.getClass().getSimpleName());
            if (next == Mode.CLASSES) {
                for (String kind : List.of("ClassLoad", "ClassUnload", "Compilation")) {
                    String event = "jdk." + kind;
                    s.enable(event).withoutStackTrace().withoutThreshold();
                    s.onEvent(event, e -> classEvent(e, kind));
                }
            } else {
                s.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(20)).withStackTrace();
                s.enable("jdk.ObjectAllocationSample").with("throttle", "100/s").withStackTrace();
                s.onEvent("jdk.ExecutionSample", e -> recordSample(e, false));
                s.onEvent("jdk.ObjectAllocationSample", e -> recordSample(e, true));
            }
            started = Instant.now().getEpochSecond();
            s.startAsync();
        } catch (Exception ex) {
            close();
            mode = next;
            status = "JFR unavailable: " + ex.getClass().getSimpleName();
        }
    }

    static String method(RecordedMethod m) {
        return m.getType().getName() + "." + m.getName();
    }

    private void classEvent(RecordedEvent e, String kind) {
        String label =
                e.getStartTime().atZone(ZoneId.systemDefault()).toLocalTime().withNano(0) + " ";
        boolean jit = kind.equals("Compilation");
        if (jit) {
            RecordedMethod m = e.getValue("method");
            if (m == null) return;
            label +=
                    String.format(
                            Locale.ROOT,
                            "    %-49.48sL%-11d%d us",
                            method(m),
                            e.getInt("compileLevel"),
                            e.getDuration().toNanos() / 1000);
        } else {
            boolean load = kind.equals("ClassLoad");
            RecordedClass c = e.getClass(load ? "loadedClass" : "unloadedClass");
            if (c == null) return;
            label += (load ? "    LOAD        " : "    UNLOAD      ") + c.getName();
        }
        synchronized (this) {
            var queue = jit ? compilations : loads;
            queue.addFirst(label);
            if (queue.size() > 256) queue.removeLast();
        }
    }

    private void recordSample(RecordedEvent e, boolean alloc) {
        var trace = e.getStackTrace();
        if (trace == null || trace.getFrames().isEmpty()) return;
        List<String> path = new ArrayList<>();
        for (var f : trace.getFrames()) {
            if (f.isJavaFrame()) path.add(method(f.getMethod()));
            if (path.size() == 48) break;
        }
        if (path.isEmpty()) return;
        Collections.reverse(path);
        var thread = alloc ? e.getThread() : e.getThread("sampledThread");
        var sample =
                new Sample(
                        e.getStartTime().getEpochSecond(),
                        alloc ? e.getClass("objectClass").getName() : "",
                        alloc ? e.getLong("weight") : 1,
                        List.copyOf(path),
                        thread == null ? "?" : thread.getJavaName());
        synchronized (this) {
            samples.addLast(sample);
            if (samples.size() > 12000) truncatedUntil = samples.removeFirst().second() + 30;
        }
    }

    public synchronized Snapshot snapshot(long now) {
        while (!samples.isEmpty() && samples.getFirst().second() <= now - 30) samples.removeFirst();
        return new Snapshot(
                List.copyOf(samples),
                List.copyOf(loads),
                List.copyOf(compilations),
                now < truncatedUntil ? "Sample limit reached" : status,
                Math.clamp(now - started, 1, 30));
    }

    public void close() {
        if (stream != null) {
            try {
                stream.close();
            } catch (RuntimeException ignored) {
            }
            stream = null;
        }
        synchronized (this) {
            samples.clear();
            loads.clear();
            compilations.clear();
            truncatedUntil = 0;
        }
        mode = Mode.OFF;
        status = "";
    }
}
