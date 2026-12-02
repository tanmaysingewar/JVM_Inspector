package com.jvminspector.monitoring;

import java.util.OptionalDouble;

public class CpuUsageCalculator {

    public OptionalDouble calculate(
            JVMMetrics previous,
            JVMMetrics current
    ) {
        long elapsedNanos =
                current.sampledAtNanos() - previous.sampledAtNanos();

        int processors = current.availableProcessors();

        if (elapsedNanos <= 0
                || previous.processCpuTimeNanos() < 0
                || current.processCpuTimeNanos()
                < previous.processCpuTimeNanos()
                || processors <= 0
                || processors != previous.availableProcessors()) {
            return OptionalDouble.empty();
        }

        long cpuDelta =
                current.processCpuTimeNanos()
                        - previous.processCpuTimeNanos();

        double percentage =
                100.0 * cpuDelta / elapsedNanos / processors;

        return OptionalDouble.of(percentage);
    }
}