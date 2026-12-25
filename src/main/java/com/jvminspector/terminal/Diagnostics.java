package com.jvminspector.terminal;

import com.jvminspector.features.jfr.FlightFeed;

import com.jvminspector.features.classes.ClassDiagnostics;
import com.jvminspector.features.classes.ClassDiagnostics.Classes;
import com.jvminspector.features.classes.ClassIndex;
import com.jvminspector.features.gc.GcEvents;
import com.jvminspector.features.gc.GcEvents.CollectionEvent;
import com.jvminspector.features.jvm.JvmDetails;
import com.jvminspector.features.jvm.JvmDetails.Machine;
import com.jvminspector.features.memory.MemoryPools;
import com.jvminspector.features.memory.MemoryPools.Buffer;
import com.jvminspector.features.memory.MemoryPools.Pool;
import com.jvminspector.features.threads.ThreadDiagnostics;

import java.lang.management.ThreadInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.management.MBeanServerConnection;

/** Coordinates the collectors needed for the active tab. */
public final class Diagnostics implements AutoCloseable {
    public record Request(int tab, long thread, ClassIndex.Entry type, int refresh) {}

    public record Data(
            long now,
            Request request,
            List<Pool> pools,
            List<Buffer> buffers,
            List<CollectionEvent> events,
            Map<Long, Double> cpu,
            Map<Long, Double> allocations,
            ThreadInfo detail,
            String deadlocks,
            Classes classes,
            Machine machine,
            FlightFeed.Snapshot feed,
            String error) {}

    private final MBeanServerConnection server;
    private final FlightFeed feed = new FlightFeed();
    private final GcEvents gc;
    private final ThreadDiagnostics threadDiagnostics = new ThreadDiagnostics();
    private final ClassDiagnostics classDiagnostics = new ClassDiagnostics();
    private final JvmDetails jvm = new JvmDetails();
    private Machine machine;

    Diagnostics(MBeanServerConnection server) {
        this.server = server;
        gc = new GcEvents(server);
    }

    Data sample(Request req, List<ThreadInfo> threads) {
        long now = System.currentTimeMillis();
        var pools = new ArrayList<Pool>();
        var buffers = new ArrayList<Buffer>();
        var threadData = threadDiagnostics.emptySnapshot();
        Classes classes = null;
        String error = "";
        gc.start();
        try {
            feed.select(server, switch (req.tab()) {
                case 5 -> FlightFeed.Mode.CLASSES;
                case 7, 8 -> FlightFeed.Mode.PROFILING;
                default -> FlightFeed.Mode.OFF;
            });
            switch (req.tab()) {
                case 1, 3 -> {
                    threadData = threadDiagnostics.sample(server, now, req.thread(), threads);
                    error = threadData.error();
                }
                case 2 -> MemoryPools.sample(server, pools, buffers);
                case 5 -> {
                    var result = classDiagnostics.sample(server, req.refresh(), req.type(), pools);
                    classes = result.classes();
                    error = result.error();
                }
                case 6 -> machine = jvm.sample(server);
                default -> {}
            }
        } catch (Exception ex) {
            error = "Unavailable: " + ex.getClass().getSimpleName();
        }
        if (req.tab() != 5) classDiagnostics.reset();
        if ((req.tab() == 2 || req.tab() == 4) && !gc.error().isEmpty()) error = gc.error();
        return new Data(
                now,
                req,
                List.copyOf(pools),
                List.copyOf(buffers),
                gc.snapshot(),
                threadData.cpu(),
                threadData.allocations(),
                threadData.detail(),
                threadData.deadlocks(),
                classes,
                machine,
                feed.snapshot(now / 1000),
                error);
    }

    @Override
    public void close() {
        feed.close();
        gc.close();
    }
}
