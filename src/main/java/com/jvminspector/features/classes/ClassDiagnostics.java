package com.jvminspector.features.classes;

import static java.lang.management.ManagementFactory.getPlatformMXBean;
import static java.lang.management.ManagementFactory.getPlatformMXBeans;

import com.jvminspector.features.memory.MemoryPools.Pool;

import java.lang.management.ClassLoadingMXBean;
import java.lang.management.CompilationMXBean;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.RuntimeMXBean;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import javax.management.MBeanServerConnection;

/** Tracks class loading and refreshes the target's class index on request. */
public final class ClassDiagnostics {
    public record Trend(double live, double added, double meta) {}

    private final Deque<Trend> trends = new ArrayDeque<>();

    public record Classes(
            List<Trend> trends,
            String compiler,
            int live,
            long total,
            long unloaded,
            long added,
            long removed,
            long compilerMs,
            ClassIndex index,
            ClassIndex.Entry inspected,
            List<String> members) {}
    private ClassIndex index;
    private ClassIndex.Entry inspected;
    private List<String> members = List.of();
    private int refresh = -1;
    private long loaded = -1, unloaded;

    public record Result(Classes classes, String error) {}

    public Result sample(MBeanServerConnection server, int requestedRefresh,
            ClassIndex.Entry type, List<Pool> pools) throws Exception {
        String error = "";
        var bean = getPlatformMXBean(server, ClassLoadingMXBean.class);
        long total = bean.getTotalLoadedClassCount(),
                gone = bean.getUnloadedClassCount();
        var compiler = getPlatformMXBean(server, CompilationMXBean.class);
        if (refresh != requestedRefresh) {
            refresh = requestedRefresh;
            index = null;
            try {
                index = ClassIndex.read(server);
            } catch (Exception e) {
                error = "Class index unavailable";
            }
        }
        if (type != null && !type.equals(inspected)) {
            var runtime = getPlatformMXBean(server, RuntimeMXBean.class);
            members =
                    ClassIndex.inspect(
                            type,
                            runtime.getClassPath(),
                            runtime.getSystemProperties().get("user.dir"));
            inspected = type;
        }
        double meta = 0;
        for (var p : getPlatformMXBeans(server, MemoryPoolMXBean.class)) {
            if (p.getType() != MemoryType.NON_HEAP) continue;
            var usage = p.getUsage();
            if (usage == null) continue;
            if (p.getName().equals("Metaspace")) meta = usage.getUsed() / 1048576.0;
            pools.add(new Pool(p.getName(), p.getType(), usage));
        }
        int live = bean.getLoadedClassCount();
        trends.addLast(new Trend(live, loaded < 0 ? 0 : total - loaded, meta));
        if (trends.size() > 90) trends.removeFirst();
        var classes =
                new Classes(
                        List.copyOf(trends),
                        compiler == null ? "No compiler" : compiler.getName(),
                        live,
                        total,
                        gone,
                        loaded < 0 ? 0 : total - loaded,
                        loaded < 0 ? 0 : gone - unloaded,
                        compiler != null
                                        && compiler
                                                .isCompilationTimeMonitoringSupported()
                                ? compiler.getTotalCompilationTime()
                                : -1,
                        index,
                        inspected,
                        members);
        loaded = total;
        unloaded = gone;
        return new Result(classes, error);
    }

    public void reset() {
        loaded = -1;
        trends.clear();
        index = null;
        refresh = -1;
        inspected = null;
        members = List.of();
    }
}
