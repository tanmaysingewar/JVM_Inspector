package com.jvminspector.terminal;

import com.jvminspector.monitoring.JVMMetrics;

import java.io.PrintWriter;
import java.util.OptionalDouble;

public class MetricsRenderer {

    private static final double BYTES_PER_MIB = 1048576.0;

    public void render(
            JVMMetrics metrics,
            OptionalDouble cpuUsage,
            PrintWriter out
    ) {
        out.println("JVM uptime: " + metrics.uptimeMillis() + " ms");

        out.printf("Heap used: %.2f MiB%n",
                metrics.heapUsedBytes() / BYTES_PER_MIB);

        out.printf("Heap committed: %.2f MiB%n",
                metrics.heapCommittedBytes() / BYTES_PER_MIB);

        if (metrics.heapMaxBytes() >= 0) {
            out.printf("Heap maximum: %.2f MiB%n",
                    metrics.heapMaxBytes() / BYTES_PER_MIB);
        } else {
            out.println("Heap maximum: N/A");
        }

        if (metrics.heapMaxBytes() > 0) {
            out.printf("Heap utilization: %.2f%%%n",
                    100.0 * metrics.heapUsedBytes()
                            / metrics.heapMaxBytes());
        } else {
            out.println("Heap utilization: N/A");
        }

        out.printf("Non-heap used: %.2f MiB%n",
                metrics.nonHeapUsedBytes() / BYTES_PER_MIB);

        out.println("Live platform threads: "
                + metrics.livePlatformThreads());

        out.println("Peak platform threads: "
                + metrics.peakPlatformThreads());

        if (metrics.garbageCollectors().isEmpty()) {
            out.println("Garbage collection statistics: N/A");
        }

        for (var collector : metrics.garbageCollectors()) {
            out.println("Garbage collector: " + collector.name());

            out.println("  Cumulative collections: "
                    + (collector.collectionCount() >= 0
                    ? Long.toString(collector.collectionCount())
                    : "N/A"));

            out.println("  Cumulative collection time: "
                    + (collector.collectionTimeMillis() >= 0
                    ? collector.collectionTimeMillis() + " ms"
                    : "N/A"));
        }

        if (cpuUsage.isPresent()) {
            out.printf(
                    "Process CPU (normalized across %d processors): %.2f%%%n",
                    metrics.availableProcessors(),
                    cpuUsage.getAsDouble()
            );
        } else {
            out.println("Process CPU: N/A");
        }

        out.flush();
    }
}