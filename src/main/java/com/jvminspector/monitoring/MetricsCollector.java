package com.jvminspector.monitoring;

import com.sun.management.OperatingSystemMXBean;

import javax.management.MBeanServerConnection;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.RuntimeMXBean;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.List;
import java.lang.management.ThreadInfo;
import java.util.Comparator;

public class MetricsCollector {

    private final RuntimeMXBean runtime;
    private final MemoryMXBean memory;
    private final ThreadMXBean threads;
    private final OperatingSystemMXBean operatingSystem;
    private final List<GarbageCollectorMXBean> garbageCollectors;

    public MetricsCollector(MBeanServerConnection server) throws IOException {
        runtime = ManagementFactory.newPlatformMXBeanProxy(
                server,
                ManagementFactory.RUNTIME_MXBEAN_NAME,
                RuntimeMXBean.class
        );

        memory = ManagementFactory.newPlatformMXBeanProxy(
                server,
                ManagementFactory.MEMORY_MXBEAN_NAME,
                MemoryMXBean.class
        );

        threads = ManagementFactory.newPlatformMXBeanProxy(
                server,
                ManagementFactory.THREAD_MXBEAN_NAME,
                ThreadMXBean.class
        );

        operatingSystem = ManagementFactory.newPlatformMXBeanProxy(
                server,
                ManagementFactory.OPERATING_SYSTEM_MXBEAN_NAME,
                OperatingSystemMXBean.class
        );

        garbageCollectors = ManagementFactory.getPlatformMXBeans(
                server,
                GarbageCollectorMXBean.class
        );
    }

    public JVMMetrics collect() throws IOException {
        try {
            return collectSnapshot();
        } catch (RuntimeException exception) {
            Throwable cause = exception;

            while (cause != null) {
                if (cause instanceof IOException) {
                    throw new IOException(
                            "Unable to collect metrics from the target JVM.",
                            exception
                    );
                }

                cause = cause.getCause();
            }

            throw exception;
        }
    }

    public List<ThreadInfo> collectThreadDetails() {
        long[] threadIds = threads.getAllThreadIds();
        ThreadInfo[] threadInfos = threads.getThreadInfo(threadIds);

        List<ThreadInfo> details = new ArrayList<>();

        for (ThreadInfo info : threadInfos) {
            if (info != null) {
                details.add(info);
            }
        }

        details.sort(Comparator.comparingLong(ThreadInfo::getThreadId));

        return List.copyOf(details);
    }

    private JVMMetrics collectSnapshot() {
        var heap = memory.getHeapMemoryUsage();
        var nonHeap = memory.getNonHeapMemoryUsage();

        var gcMetrics =
                new ArrayList<JVMMetrics.GarbageCollectorMetrics>();

        for (var collector : garbageCollectors) {
            gcMetrics.add(new JVMMetrics.GarbageCollectorMetrics(
                    collector.getName(),
                    collector.getCollectionCount(),
                    collector.getCollectionTime()
            ));
        }

        long processCpuTime = operatingSystem.getProcessCpuTime();
        long sampledAt = System.nanoTime();

        return new JVMMetrics(
                sampledAt,
                runtime.getUptime(),
                heap.getUsed(),
                heap.getCommitted(),
                heap.getMax(),
                nonHeap.getUsed(),
                processCpuTime,
                operatingSystem.getAvailableProcessors(),
                threads.getThreadCount(),
                threads.getPeakThreadCount(),
                gcMetrics
        );
    }
}