package com.jvminspector.terminal;

import com.jvminspector.monitoring.JVMMetrics;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

/** Immutable, bounded history published together with each live sample. */
public final class MetricHistory {
    public static final int LIMIT = 180;

    public record Sample(double cpuPercent, double heapUsedMiB, int threads) {}

    private MetricHistory() {}

    public static List<Sample> append(List<Sample> history, JVMMetrics metrics, OptionalDouble cpu) {
        var next = new ArrayList<Sample>(Math.min(LIMIT, history.size() + 1));
        next.addAll(history.subList(Math.max(0, history.size() - LIMIT + 1), history.size()));
        next.add(new Sample(cpu.orElse(Double.NaN), metrics.heapUsedBytes() / 1048576.0,
                metrics.livePlatformThreads()));
        return List.copyOf(next);
    }
}
