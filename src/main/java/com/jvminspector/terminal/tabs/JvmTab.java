package com.jvminspector.terminal.tabs;

import com.jvminspector.features.jvm.JvmDetails.Machine;
import com.jvminspector.features.jvm.ObjectLayoutEstimate;
import com.jvminspector.terminal.DashboardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class JvmTab extends TabView {
    private boolean compact;

    public void toggleHeaders() {
        compact = !compact;
    }

    private static String flagMiB(Map<String, String> values, String option) {
        try {
            return mib(Long.parseLong(values.get(option))) + " MiB";
        } catch (NumberFormatException unavailable) {
            return "—";
        }
    }

    @Override
    protected void render() {
        var m = data.machine();
        if (m == null) return;
        hint = "↑↓ Select flag   L Compare headers";
        var v = m.values();
        var estimate = ObjectLayoutEstimate.stock(v, compact);
        int header = estimate.headerBytes(), alignment = estimate.alignment();
        long size = estimate.objectBytes(), array = estimate.referenceArrayBytes();
        var flags =
                m.flags().stream()
                        .map(
                                f ->
                                        fmt(
                                                "%-36.35s %-16.15s %s",
                                                f.getName(), f.getValue(), f.getOrigin()))
                        .toList();
        String gc =
                v.keySet().stream()
                        .filter(
                                k ->
                                        k.startsWith("Use")
                                                && k.endsWith("GC")
                                                && "true".equals(v.get(k)))
                        .findFirst()
                        .orElse("");
        var memory =
                List.of(
                        gc.isEmpty()
                                ? "Collector unavailable"
                                : gc.substring(3, gc.length() - 2) + " GC",
                        "",
                        "Heap limit          " + flagMiB(v, "MaxHeapSize"),
                        "Code cache          " + flagMiB(v, "ReservedCodeCacheSize"),
                        "Thread stack        " + v.getOrDefault("ThreadStackSize", "—") + " KiB",
                        "Object alignment    " + alignment + " bytes",
                        "",
                        "Initial heap        " + flagMiB(v, "InitialHeapSize"));
        grid.panel(1, 1, 50, 10, "JAVA RUNTIME", runtimeRows(m));
        grid.panel(53, 1, 47, 10, "HOST", hostRows(m));
        grid.panel(102, 1, 48, 10, "MEMORY SETTINGS", memory);
        var layout =
                List.of(
                        "Stock(int sku, int quantity)       "
                                + (compact ? "Alternate headers" : "Current flags"),
                        "",
                        "██".repeat(header)
                                + "▒▒▒▒▒▒▒▒▓▓▓▓▓▓▓▓"
                                + "░░".repeat((int) Math.min(30, size - header - 8)),
                        "",
                        "██  Object header           " + header + " B",
                        "▒▒  sku                      4 B",
                        "▓▓  quantity                 4 B",
                        "░░  Alignment padding        " + (size - header - 8) + " B",
                        "",
                        "One Stock                 " + size + " bytes",
                        "1M records                " + size + " MB",
                        fmt("Reference array           %,d B", array),
                        fmt("#Combined size             %,d B", estimate.combinedBytes()),
                        "",
                        compact ? "[ L ] Restore current layout" : "[ L ] Compare headers",
                        "",
                        "!Illustration only. JVM flags stay unchanged.");
        var options =
                new ArrayList<>(
                        List.of(
                                "!  Option                               Value            Origin",
                                ""));
        options.addAll(window(flags, grid.inside(12, 19) - 5));
        if (!flags.isEmpty()) {
            var flag = m.flags().get(index);
            options.add("~" + flag.getName() + " = " + flag.getValue());
            options.add(explain(flag));
            options.add(
                    "Origin "
                            + flag.getOrigin()
                            + " · "
                            + (flag.isWriteable() ? "manageable" : "startup setting"));
        }
        grid.panel(1, 12, 83, 19, "HOTSPOT FLAGS", options);
        grid.panel(86, 12, 64, 19, "OBJECT LAYOUT  /  ESTIMATE", layout);
    }

    private static List<String> runtimeRows(Machine machine) {
        var runtime = machine.runtime();
        return List.of(
                runtime.vmName(),
                "",
                "Java version        " + runtime.vmVersion(),
                "Vendor              " + runtime.vendor(),
                "Process             " + runtime.pid(),
                "Uptime              " + DashboardView.uptime(runtime.uptimeMillis()));
    }

    private static List<String> hostRows(Machine machine) {
        var host = machine.host();
        long total = host.totalMemory(), free = host.freeMemory();
        var files = host.openFiles();
        return List.of(
                host.name() + "  /  " + host.architecture(),
                "",
                "Processors          " + host.processors() + " logical",
                "Physical memory     " + total / 1048576 + " MiB",
                "Available           " + free / 1048576 + " MiB",
                bar(total - free, total, 31) + "   " + share(total - free, total),
                "",
                files == null ? "" : "Open files          " + files.open() + " / " + files.maximum());
    }

    private static String explain(com.sun.management.VMOption flag) {
        return switch (flag.getName()) {
            case "InitialHeapSize" -> "Initial Java heap size in bytes";
            case "MaxHeapSize" -> "Upper limit on the Java heap in bytes";
            case "MaxMetaspaceSize" -> "Class metadata memory limit in bytes";
            case "UseCompressedOops" -> "Use narrow references to heap objects";
            case "UseCompressedClassPointers" -> "Compress class pointers in headers";
            case "ObjectAlignmentInBytes" -> "Round each object up to this boundary";
            case "UseCompactObjectHeaders" -> "Pack the class and mark into one word";
            case "TieredCompilation" -> "Use multiple levels of JIT compilation";
            case "ReservedCodeCacheSize" -> "Address space reserved for compiled code";
            case "ThreadStackSize" -> "Platform thread stack size in KiB";
            case "ParallelGCThreads" -> "Parallel garbage collection workers";
            case "ConcGCThreads" -> "Concurrent garbage collection workers";
            case "UseG1GC", "UseParallelGC", "UseZGC", "UseSerialGC", "UseShenandoahGC" ->
                    "Select this garbage collector at startup";
            case "HeapDumpOnOutOfMemoryError" -> "Dump heap on out-of-memory errors";
            case "HeapDumpPath" -> "Destination for heap dump files";
            case "HeapDumpBeforeFullGC", "HeapDumpAfterFullGC" ->
                    "Capture heap around full collections";
            case "HeapDumpGzipLevel" -> "Compression level for heap dumps";
            case "MinHeapFreeRatio", "MaxHeapFreeRatio" -> "Free space target after collection (%)";
            case "SoftMaxHeapSize" -> "Heap size target the collector tries to honor";
            case "PrintClassHistogram" -> "Print class statistics on a diagnostic signal";
            case "PrintConcurrentLocks" -> "Include concurrent locks in thread dumps";
            case "ShowCodeDetailsInExceptionMessages" ->
                    "Include code details in exception messages";
            default -> "HotSpot diagnostic option";
        };
    }

}
