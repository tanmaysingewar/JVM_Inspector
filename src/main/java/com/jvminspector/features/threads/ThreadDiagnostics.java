package com.jvminspector.features.threads;

import static java.lang.management.ManagementFactory.getPlatformMXBean;

import com.sun.management.ThreadMXBean;

import java.lang.management.ThreadInfo;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.management.MBeanServerConnection;

/** Samples CPU, allocation counters, and lock information for platform threads. */
public final class ThreadDiagnostics {
    public record Snapshot(
            Map<Long, Double> cpu, Map<Long, Double> allocations,
            ThreadInfo detail, String deadlocks, String error) {}

    private Map<Long, Long> previous = new HashMap<>();
    private long lastCpu, checked, lastAllocation;
    private Map<Long, Long> previousBytes = Map.of();
    private String deadlocks = "Not checked";

    public Snapshot sample(MBeanServerConnection server, long now, long thread,
            List<ThreadInfo> threads) {
        var cpu = new HashMap<Long, Double>();
        var allocations = new HashMap<Long, Double>();
        ThreadInfo detail = null;
        String error = "";
        try {
            var bean = getPlatformMXBean(server, ThreadMXBean.class);
            if (thread > 0) detail = bean.getThreadInfo(thread, 64);
            if (now - checked >= 15000) {
                checked = now;
                var ids = bean.findDeadlockedThreads();
                deadlocks =
                        ids == null ? "No deadlocks" : "Deadlock " + Arrays.toString(ids);
            }
            var ids = threads.stream().mapToLong(ThreadInfo::getThreadId).toArray();
            if (bean.isThreadCpuTimeSupported() && bean.isThreadCpuTimeEnabled()) {
                var times = bean.getThreadCpuTime(ids);
                long tick = System.nanoTime();
                var next = new HashMap<Long, Long>();
                for (int i = 0; i < ids.length; i++) {
                    if (times[i] < 0) continue;
                    Long old = previous.get(ids[i]);
                    if (old != null && times[i] >= old)
                        cpu.put(ids[i], 100.0 * (times[i] - old) / (tick - lastCpu));
                    next.put(ids[i], times[i]);
                }
                previous = next;
                lastCpu = tick;
            }
            if (bean.isThreadAllocatedMemorySupported()
                    && bean.isThreadAllocatedMemoryEnabled()) {
                var bytes = bean.getThreadAllocatedBytes(ids);
                long tick = System.nanoTime();
                var next = new HashMap<Long, Long>();
                for (int i = 0; i < ids.length; i++) {
                    if (bytes[i] < 0) continue;
                    Long old = previousBytes.get(ids[i]);
                    if (old != null && bytes[i] >= old && tick > lastAllocation)
                        allocations.put(
                                ids[i], (bytes[i] - old) * 1e9 / (tick - lastAllocation));
                    next.put(ids[i], bytes[i]);
                }
                previousBytes = next;
                lastAllocation = tick;
            }
        } catch (Exception ex) {
            error = "Unavailable: " + ex.getClass().getSimpleName();
        }
        return new Snapshot(Map.copyOf(cpu), Map.copyOf(allocations), detail, deadlocks, error);
    }

    public Snapshot emptySnapshot() {
        return new Snapshot(Map.of(), Map.of(), null, deadlocks, "");
    }
}
