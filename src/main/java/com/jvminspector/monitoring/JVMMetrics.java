package com.jvminspector.monitoring;

import java.util.List;

public record JVMMetrics(
        long sampledAtNanos,
        long uptimeMillis,
        long heapUsedBytes,
        long heapCommittedBytes,
        long heapMaxBytes,
        long nonHeapUsedBytes,
        long processCpuTimeNanos,
        int availableProcessors,
        int livePlatformThreads,
        int peakPlatformThreads,
        List<GarbageCollectorMetrics> garbageCollectors
) {

    public JVMMetrics {
        garbageCollectors = List.copyOf(garbageCollectors);
    }

    public record GarbageCollectorMetrics(
            String name,
            long collectionCount,
            long collectionTimeMillis
    ) {
    }
}