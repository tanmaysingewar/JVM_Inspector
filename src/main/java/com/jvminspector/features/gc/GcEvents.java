package com.jvminspector.features.gc;

import static java.lang.management.ManagementFactory.getPlatformMXBean;
import static java.lang.management.ManagementFactory.getPlatformMXBeans;

import com.sun.management.GarbageCollectionNotificationInfo;
import com.sun.management.GcInfo;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.lang.management.RuntimeMXBean;
import java.util.*;

import javax.management.MBeanServerConnection;
import javax.management.Notification;
import javax.management.NotificationListener;
import javax.management.ObjectName;
import javax.management.openmbean.CompositeData;

/** Subscribes once per JVM and keeps recent collection events for Memory and GC. */
public final class GcEvents implements AutoCloseable {
    public record CollectionEvent(
            long time, String name, String cause, String action, GcInfo info, Set<String> heaps) {
        private long sum(Map<String, MemoryUsage> map) {
            return heaps.stream()
                    .filter(map::containsKey)
                    .mapToLong(k -> map.get(k).getUsed())
                    .sum();
        }

        public long before() {
            return sum(info.getMemoryUsageBeforeGc());
        }

        public long after() {
            return sum(info.getMemoryUsageAfterGc());
        }
    }

    private final MBeanServerConnection server;
    private final Deque<CollectionEvent> events = new ArrayDeque<>();
    private final List<ObjectName> listeners = new ArrayList<>();
    private final NotificationListener listener = this::gc;
    private Set<String> heaps = Set.of();
    private long epoch;
    private boolean subscribed;
    private String gcError = "";

    public GcEvents(MBeanServerConnection server) {
        this.server = server;
    }

    public void start() {
        if (!subscribed) {
            subscribed = true;
            try {
                subscribe();
            } catch (Exception ex) {
                gcError = "GC notifications unavailable";
            }
        }
    }

    public String error() {
        return gcError;
    }

    public List<CollectionEvent> snapshot() {
        synchronized (events) {
            return List.copyOf(events);
        }
    }

    private void gc(Notification n, Object ignored) {
        if (!GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION.equals(n.getType()))
            return;
        var event = GarbageCollectionNotificationInfo.from((CompositeData) n.getUserData());
        var info = event.getGcInfo();
        synchronized (events) {
            events.addFirst(
                    new CollectionEvent(
                            epoch + info.getEndTime(),
                            event.getGcName(),
                            event.getGcCause(),
                            event.getGcAction(),
                            info,
                            heaps));
            if (events.size() > 512) events.removeLast();
        }
    }

    private void subscribe() throws Exception {
        var names = new HashSet<String>();
        for (var pool : getPlatformMXBeans(server, MemoryPoolMXBean.class))
            if (pool.getType() == MemoryType.HEAP) names.add(pool.getName());
        heaps = Set.copyOf(names);
        epoch = getPlatformMXBean(server, RuntimeMXBean.class).getStartTime();
        for (var bean :
                getPlatformMXBeans(server, GarbageCollectorMXBean.class)) {
            server.addNotificationListener(bean.getObjectName(), listener, null, null);
            listeners.add(bean.getObjectName());
        }
    }

    @Override
    public void close() {
        for (var name : listeners)
            try {
                server.removeNotificationListener(name, listener);
            } catch (Exception ignored) {
            }
    }
}
