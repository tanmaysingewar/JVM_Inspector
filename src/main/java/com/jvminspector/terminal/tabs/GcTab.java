package com.jvminspector.terminal.tabs;

import static com.jvminspector.terminal.InspectorGrid.*;

import com.jvminspector.monitoring.JVMMetrics;
import com.jvminspector.terminal.InspectorGrid;
import com.jvminspector.features.gc.GcEvents.CollectionEvent;

import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;

import java.util.*;

public final class GcTab extends TabView {
    private CollectionEvent pinned, selectedEvent;
    private boolean detail;

    @Override
    public void reset() {
        super.reset();
        pinned = null;
        detail = false;
    }

    @Override
    public boolean back() {
        if (!detail) return false;
        detail = false;
        scroll = 0;
        return true;
    }

    public boolean handle(int key, boolean enter) {
        if (key == 'l') {
            pinned = null;
            index = 0;
            detail = false;
            return true;
        }
        if (enter && selectedEvent != null) {
            detail = !detail;
            pinned = selectedEvent;
            scroll = 0;
            return true;
        }
        return false;
    }

    @Override
    public void move(int delta) {
        if (detail) scroll(delta);
        else {
            if (delta != 0) pinned = null;
            super.move(delta);
        }
    }

    public static List<AttributedString> collectors(InspectorGrid grid, JVMMetrics metrics) {
        var rows = new ArrayList<AttributedString>();
        rows.add(line("Collector           Count  Total     Avg", DIM));
        if (grid.inside(1, 7) >= 5) rows.add(AttributedString.EMPTY);
        for (var gc : metrics.garbageCollectors()) {
            long n = gc.collectionCount(), ms = gc.collectionTimeMillis();
            rows.add(
                    new AttributedStringBuilder()
                            .style(TEXT)
                            .append(
                                    fmt(
                                            "%-20.19s%-7s%-10s",
                                            clean(gc.name()),
                                            n < 0 ? "—" : n,
                                            ms < 0 ? "—" : ms + " ms"))
                            .style(MINT)
                            .append(n > 0 && ms >= 0 ? fmt("%.2f ms", 1.0 * ms / n) : "—")
                            .toAttributedString());
        }
        return rows;
    }

    public static List<String> changes(CollectionEvent e) {
        if (e == null) return List.of("Awaiting collection");
        var out = new ArrayList<String>();
        out.add("#" + e.name() + " #" + e.info().getId() + "   " + e.info().getDuration() + " ms");
        out.add("~" + e.cause() + "   " + clock(e.time()));
        out.add(
                "Heap "
                        + mib(e.before())
                        + " to "
                        + mib(e.after())
                        + " MiB   "
                        + share(e.before() - e.after(), e.before())
                        + " freed");
        out.add("#Pool                 Before     After    Δ MiB");
        var before = e.info().getMemoryUsageBeforeGc();
        var after = e.info().getMemoryUsageAfterGc();
        for (String key : new TreeSet<>(before.keySet())) {
            if (!after.containsKey(key)) continue;
            long x = before.get(key).getUsed(), y = after.get(key).getUsed();
            out.add(
                    fmt(
                            "%-19.19s %7s %9s %+8.2f   %s",
                            key, mib(x), mib(y), (y - x) / 1048576.0, share(y - x, x)));
        }
        return out;
    }

    @Override
    protected void render() {
        hint = "↑↓ Event   Enter Inspect   L Latest";
        var all = data.events();
        var recent = all.stream().filter(e -> e.time() > data.now() - 60000).toList();
        if (pinned != null && all.contains(pinned)) index = all.indexOf(pinned);
        start(all.size(), grid.inside(19, 12));
        selectedEvent = pinned != null ? pinned : all.isEmpty() ? null : all.get(index);
        if (index != 0) pinned = selectedEvent;
        var durations = recent.stream().mapToLong(e -> e.info().getDuration()).summaryStatistics();
        var stats =
                List.of(
                        "#" + recent.size() + " collections",
                        "Total " + durations.getSum() + " ms",
                        "Longest " + (recent.isEmpty() ? 0 : durations.getMax()) + " ms",
                        fmt("Mean %.2f ms", durations.getAverage()),
                        "Reclaimed "
                                + mib(recent.stream().mapToLong(e -> e.before() - e.after()).sum())
                                + " MiB");
        if (detail && selectedEvent != null) {
            var e = selectedEvent;
            long max = Math.max(e.before(), e.after());
            int length = Math.max(2, grid.span(1, 94) - 30);
            grid.panel(
                    1,
                    1,
                    94,
                    11,
                    "COLLECTION  /  " + e.name() + " #" + e.info().getId(),
                    List.of(
                            clock(e.time())
                                    + "     "
                                    + e.cause()
                                    + "     "
                                    + e.info().getDuration()
                                    + " ms",
                            "",
                            "!Used heap before and after collection",
                            "",
                            "~Before   "
                                    + bar(e.before(), max, length)
                                    + "   "
                                    + mib(e.before())
                                    + " MiB",
                            "#After    "
                                    + bar(e.after(), max, length)
                                    + "   "
                                    + mib(e.after())
                                    + " MiB",
                            "",
                            fmt(
                                    "%.1f MiB reclaimed    /    %s of heap used before this"
                                            + " collection",
                                    (e.before() - e.after()) / 1048576.0,
                                    share(e.before() - e.after(), e.before()))));
            grid.panel(
                    97,
                    1,
                    53,
                    11,
                    "TRIGGER",
                    List.of(
                            "#" + e.cause(),
                            "",
                            e.action(),
                            "",
                            "Started " + e.info().getStartTime() + " ms after launch",
                            "Ended " + e.info().getEndTime() + " ms after launch",
                            index + 1 < all.size()
                                    ? "Previous " + clock(all.get(index + 1).time())
                                    : ""));
            var pools = changes(e);
            grid.panel(
                    1,
                    13,
                    94,
                    18,
                    "POOL CHANGES  /  MiB",
                    scrolled(pools.subList(3, pools.size()), grid.inside(13, 18)));
            grid.panel(97, 13, 53, 18, "LIVE PERFORMANCE  /  60s", stats);
            hint = "↑ ↓ Pools    Enter Timeline    L Latest";
            return;
        }
        var bins = new Double[60];
        Arrays.fill(bins, 0.0);
        for (var e : recent) {
            int i = Math.clamp(59 - (data.now() - e.time()) / 1000, 0, 59);
            bins[i] = Math.max(bins[i], (double) e.info().getDuration());
        }
        var graph =
                chart(
                        Arrays.asList(bins),
                        60,
                        width - 5,
                        grid.inside(1, 8) - 1,
                        Math.max(1, durations.getMax()),
                        "#");
        graph.add("!        60s ago    ·    " + stats.get(2) + "    ·    " + stats.get(1));
        grid.panel(1, 1, 149, 8, "COLLECTION DURATION  /  LAST 60s", graph);
        var heap =
                new ArrayList<>(
                        List.of(
                                mib(state.metrics().heapUsedBytes())
                                        + " MiB now      "
                                        + stats.getLast()
                                        + "     /     "
                                        + recent.size()
                                        + " collections in 60s"));
        heap.addAll(history(grid.span(1, 94) - 5, grid.inside(10, 8) - 2));
        heap.add("!60s ago" + " ".repeat(Math.max(0, grid.span(1, 94) - 15)) + "Now");
        grid.panel(1, 10, 94, 8, "HEAP HISTORY  /  USED", heap);
        grid.paint(97, 10, 53, 8, "GARBAGE COLLECTION  /  SINCE START", collectors(grid, state.metrics()));
        var events =
                new ArrayList<>(
                        List.of(
                                "!  Time         Type       Cause                   Duration  "
                                        + " Before    After     Freed",
                                ""));
        events.addAll(
                window(
                        all.stream()
                                .map(
                                        e ->
                                                fmt(
                                                        "%-13s%-11.10s%-24.23s%-11s%-10s%-10s%.1f",
                                                        clock(e.time()),
                                                        e.name(),
                                                        e.cause(),
                                                        e.info().getDuration() + " ms",
                                                        mib(e.before()),
                                                        mib(e.after()),
                                                        (e.before() - e.after()) / 1048576.0))
                                .toList(),
                        grid.inside(19, 12) - 2));
        if (all.isEmpty()) events.add("Awaiting collection");
        grid.panel(
                1,
                19,
                94,
                12,
                "GC EVENTS  /  "
                        + (pinned == null ? "FOLLOWING LATEST" : "PINNED " + clock(pinned.time())),
                events);
        grid.panel(
                97,
                19,
                53,
                12,
                "SELECTED GC"
                        + (selectedEvent == null ? "" : "  /  " + clock(selectedEvent.time())),
                changes(selectedEvent));
    }

}
