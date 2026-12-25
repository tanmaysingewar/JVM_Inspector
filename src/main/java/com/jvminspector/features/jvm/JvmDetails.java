package com.jvminspector.features.jvm;

import static java.lang.management.ManagementFactory.getPlatformMXBean;

import com.sun.management.HotSpotDiagnosticMXBean;
import com.sun.management.OperatingSystemMXBean;
import com.sun.management.UnixOperatingSystemMXBean;
import com.sun.management.VMOption;

import java.lang.management.RuntimeMXBean;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.management.MBeanServerConnection;

/** Reads runtime, operating-system, and HotSpot configuration data. */
public final class JvmDetails {
    public record RuntimeDetails(
            String vmName, String vmVersion, String vendor, long pid, long uptimeMillis) {}

    public record OpenFiles(long open, long maximum) {}

    public record HostDetails(
            String name, String architecture, int processors, long totalMemory, long freeMemory,
            OpenFiles openFiles) {}

    public record Machine(
            RuntimeDetails runtime, HostDetails host, List<VMOption> flags,
            Map<String, String> values) {}

    private String bits;
    private List<VMOption> options;

    public Machine sample(MBeanServerConnection server) throws Exception {
        var runtime = getPlatformMXBean(server, RuntimeMXBean.class);
        var os = getPlatformMXBean(server, OperatingSystemMXBean.class);
        if (options == null) {
            var bean = getPlatformMXBean(server, HotSpotDiagnosticMXBean.class);
            var flags = new TreeMap<String, VMOption>();
            for (var f : bean.getDiagnosticOptions()) flags.put(f.getName(), f);
            for (var key :
                    List.of(
                            "UseCompressedOops",
                            "UseCompressedClassPointers",
                            "UseCompactObjectHeaders",
                            "ObjectAlignmentInBytes",
                            "InitialHeapSize",
                            "MaxHeapSize",
                            "MaxMetaspaceSize",
                            "ReservedCodeCacheSize",
                            "ThreadStackSize",
                            "UseG1GC",
                            "UseParallelGC",
                            "UseZGC",
                            "UseSerialGC",
                            "UseShenandoahGC",
                            "TieredCompilation",
                            "ParallelGCThreads",
                            "ConcGCThreads")) {
                try {
                    flags.put(key, bean.getVMOption(key));
                } catch (IllegalArgumentException ignored) {
                }
            }
            bits = runtime.getSystemProperties().getOrDefault("sun.arch.data.model", "64");
            options = List.copyOf(flags.values());
        }
        var values = new TreeMap<String, String>();
        for (var f : options) values.put(f.getName(), f.getValue());
        values.put("bits", bits);
        long total = os.getTotalMemorySize(), free = os.getFreeMemorySize();
        OpenFiles files = os instanceof UnixOperatingSystemMXBean unix
                ? new OpenFiles(unix.getOpenFileDescriptorCount(), unix.getMaxFileDescriptorCount())
                : null;
        return new Machine(
                new RuntimeDetails(runtime.getVmName(), runtime.getVmVersion(),
                        runtime.getVmVendor(), runtime.getPid(), runtime.getUptime()),
                new HostDetails(os.getName(), os.getArch(), os.getAvailableProcessors(),
                        total, free, files),
                options,
                values);
    }
}
