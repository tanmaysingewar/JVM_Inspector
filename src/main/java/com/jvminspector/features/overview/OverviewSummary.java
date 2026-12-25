package com.jvminspector.features.overview;

import com.jvminspector.monitoring.JVMMetrics;

import java.lang.management.ThreadInfo;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

/** The latest core metrics and platform thread summary shown together in Overview. */
public record OverviewSummary(
        JVMMetrics metrics,
        OptionalDouble cpu,
        String deadlocks,
        Map<Thread.State, Long> threadStates) {

    public static OverviewSummary from(
            JVMMetrics metrics, OptionalDouble cpu, String deadlocks, List<ThreadInfo> threads) {
        var counts = new EnumMap<Thread.State, Long>(Thread.State.class);
        for (var thread : threads) counts.merge(thread.getThreadState(), 1L, Long::sum);
        return new OverviewSummary(metrics, cpu, deadlocks, Map.copyOf(counts));
    }

    public long count(Thread.State state) {
        return threadStates.getOrDefault(state, 0L);
    }
}
