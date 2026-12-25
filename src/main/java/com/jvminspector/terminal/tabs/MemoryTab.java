package com.jvminspector.terminal.tabs;



import java.lang.management.MemoryType;
import java.util.*;

public final class MemoryTab extends TabView {
    @Override
    public void move(int delta) {
        scroll(delta);
    }

    @Override
    protected void render() {
        var m = state.metrics();
        var heap =
                new ArrayList<>(
                        List.of(
                                mib(m.heapUsedBytes())
                                        + " MiB used    /    "
                                        + mib(m.heapMaxBytes())
                                        + " MiB maximum",
                                "",
                                "!Pool                   Share of used heap                        "
                                        + " Used      Committed",
                                ""));
        var other = new ArrayList<>(List.of(mib(m.nonHeapUsedBytes()) + " MiB used", ""));
        var buffers = new ArrayList<>(List.of("!Pool                Count            Used", ""));
        for (var p : data.pools()) {
            var u = p.usage();
            if (u == null) continue;
            if (p.type() == MemoryType.HEAP)
                heap.add(
                        fmt(
                                "%-23.22s%s%13s%14s",
                                p.name(),
                                bar(
                                        u.getUsed(),
                                        m.heapUsedBytes(),
                                        Math.max(3, grid.span(1, 96) - 58)),
                                mib(u.getUsed()) + " MiB",
                                mib(u.getCommitted()) + " MiB"));
            else
                other.add(
                        fmt(
                                "%-23.22s%10s  %s",
                                p.name(),
                                mib(u.getUsed()) + " MiB",
                                bar(u.getUsed(), u.getCommitted(), 10)));
        }
        for (var b : data.buffers())
            buffers.add(fmt("%-20.19s%-15d%s MiB", b.name(), b.count(), mib(b.used())));
        grid.panel(1, 1, 96, 10, "HEAP POOLS", heap);
        grid.panel(99, 1, 51, 10, "NON-HEAP", other);
        var plot = new ArrayList<>(List.of("~Used heap    ·    Last 60s"));
        plot.addAll(history(grid.span(1, 96) - 5, grid.inside(12, 10) - 1));
        grid.panel(1, 12, 96, 10, "HEAP HISTORY", plot);
        grid.panel(99, 12, 51, 10, "BUFFER POOLS", buffers);
        var last = new ArrayList<String>();
        if (data.events().isEmpty()) last.add("Awaiting collection");
        else {
            var e = data.events().getFirst();
            last.add(
                    "!Collector                      Heap before             Heap after            "
                            + "  Reclaimed              Duration");
            last.add("");
            last.add(
                    fmt(
                            "%-31s%-24s%-24s%-23s%d ms",
                            e.name(),
                            mib(e.before()) + " MiB",
                            mib(e.after()) + " MiB",
                            fmt("%.1f MiB", (e.before() - e.after()) / 1048576.0),
                            e.info().getDuration()));
            last.add("");
            var pools = GcTab.changes(e);
            last.addAll(
                    scrolled(pools.subList(3, pools.size()), Math.max(1, grid.inside(23, 8) - 4)));
        }
        grid.panel(1, 23, 149, 8, "LAST COLLECTION", last);
        hint = "↑ ↓ Pool changes";
    }

}
