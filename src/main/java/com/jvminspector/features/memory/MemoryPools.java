package com.jvminspector.features.memory;

import static java.lang.management.ManagementFactory.getPlatformMXBeans;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.util.List;

import javax.management.MBeanServerConnection;

/** Reads per-pool JVM memory usage and native buffer statistics through JMX. */
public final class MemoryPools {
    public record Pool(String name, MemoryType type, MemoryUsage usage) {}

    public record Buffer(String name, long count, long used, long capacity) {}

    private MemoryPools() {}

    public static void sample(MBeanServerConnection server, List<Pool> pools,
            List<Buffer> buffers) throws Exception {
        for (var p : getPlatformMXBeans(server, MemoryPoolMXBean.class))
            pools.add(new Pool(p.getName(), p.getType(), p.getUsage()));
        for (var b : getPlatformMXBeans(server, BufferPoolMXBean.class))
            buffers.add(
                    new Buffer(
                            b.getName(),
                            b.getCount(),
                            b.getMemoryUsed(),
                            b.getTotalCapacity()));
    }
}
