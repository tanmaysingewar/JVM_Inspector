package com.jvminspector.monitoring;

import com.jvminspector.terminal.MetricsRenderer;

import java.io.PrintWriter;
import java.time.Duration;
import java.util.OptionalDouble;
import java.util.concurrent.TimeUnit;
import java.io.IOException;

public class MonitoringService {

    private final MetricsCollector collector;
    private final CpuUsageCalculator calculator;
    private final MetricsRenderer renderer;

    public MonitoringService(
            MetricsCollector collector,
            CpuUsageCalculator calculator,
            MetricsRenderer renderer
    ) {
        this.collector = collector;
        this.calculator = calculator;
        this.renderer = renderer;
    }

    public void run(Duration interval, PrintWriter out)
            throws InterruptedException, IOException {

        JVMMetrics previous = null;

        while (!Thread.currentThread().isInterrupted()) {
            JVMMetrics current = collector.collect();

            OptionalDouble cpuUsage = previous == null
                    ? OptionalDouble.empty()
                    : calculator.calculate(previous, current);

            renderer.render(current, cpuUsage, out);
            out.println();
            out.flush();

            previous = current;

            TimeUnit.NANOSECONDS.sleep(interval.toNanos());
        }
    }
}