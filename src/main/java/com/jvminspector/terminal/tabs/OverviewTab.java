package com.jvminspector.terminal.tabs;

import static com.jvminspector.terminal.InspectorGrid.*;

import com.jvminspector.features.overview.OverviewSummary;
import com.jvminspector.terminal.DashboardView;
import com.jvminspector.terminal.HistoryChart;
import com.jvminspector.monitoring.MetricHistory;

import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;

import java.util.ArrayList;
import java.util.List;

public final class OverviewTab extends TabView {
    @Override
    protected void render() {
        var overview = OverviewSummary.from(
                state.metrics(), state.cpu(), data.deadlocks(), state.threadDetails());
        var m = overview.metrics();
        var cpu = new ArrayList<AttributedString>();
        var samples = state.history().stream().map(MetricHistory.Sample::cpuPercent).toList();
        double ceiling = HistoryChart.ceiling(samples, 5);
        cpu.add(
                new AttributedStringBuilder()
                        .style(WHITE)
                        .append(
                                overview.cpu().isPresent()
                                        ? fmt("%.1f%%", overview.cpu().getAsDouble())
                                        : "—")
                        .style(DIM)
                        .append(
                                fmt(
                                        "    /    %-47sUptime  %s",
                                        m.availableProcessors() + " processors",
                                        DashboardView.uptime(m.uptimeMillis())))
                        .toAttributedString());
        int w = grid.span(1, 96) - 5;
        for (String row : chart(samples, 60, w, grid.inside(1, 7) - 1, ceiling, "#"))
            cpu.add(grid.styled(row, w));
        grid.paint(1, 1, 96, 7, "CPU HISTORY", cpu);
        grid.paint(99, 1, 51, 7, "GARBAGE COLLECTION", GcTab.collectors(grid, m));
        var heap = new ArrayList<AttributedString>();
        heap.add(
                new AttributedStringBuilder()
                        .style(WHITE)
                        .append(mib(m.heapUsedBytes()) + " MiB")
                        .style(DIM)
                        .append(
                                " / "
                                        + mib(m.heapMaxBytes())
                                        + " MiB max    ·    "
                                        + mib(m.heapCommittedBytes())
                                        + " MiB committed    ·    "
                                        + mib(m.nonHeapUsedBytes())
                                        + " MiB non-heap")
                        .toAttributedString());
        heap.add(
                grid.styled(
                        "~"
                                + bar(m.heapUsedBytes(), m.heapMaxBytes(), w - 9)
                                + "  "
                                + (m.heapMaxBytes() > 0
                                        ? share(m.heapUsedBytes(), m.heapMaxBytes())
                                        : "—"),
                        w));
        for (String row : history(w, grid.inside(9, 7) - 2)) heap.add(grid.styled(row, w));
        grid.paint(1, 9, 96, 7, "HEAP MEMORY", heap);
        var summary = new ArrayList<AttributedString>();
        summary.add(
                new AttributedStringBuilder()
                        .style(WHITE)
                        .append(m.livePlatformThreads() + " live")
                        .style(DIM)
                        .append("   /   " + m.peakPlatformThreads() + " peak       ")
                        .style(overview.deadlocks().equals("No deadlocks") ? MINT : GOLD)
                        .append(clean(overview.deadlocks()))
                        .toAttributedString());
        var states =
                List.of(
                        Thread.State.RUNNABLE,
                        Thread.State.WAITING,
                        Thread.State.TIMED_WAITING,
                        Thread.State.BLOCKED);
        long[] counts = new long[4];
        int n = 0;
        for (String label : List.of("Runnable", "Waiting", "Timed waiting", "Blocked")) {
            var kind = states.get(n++);
            long count = overview.count(kind);
            counts[n - 1] = count;
            summary.add(
                    grid.styled(
                            fmt(
                                    "%-16s%s   %d",
                                    label,
                                    bar(
                                            count,
                                            m.livePlatformThreads(),
                                            Math.max(1, grid.span(99, 51) - 27)),
                                    count),
                            grid.span(99, 51) - 4));
        }
        if (grid.inside(9, 7) < 5)
            summary =
                    new ArrayList<>(
                            List.of(
                                    summary.getFirst(),
                                    line("Run " + counts[0] + "  Blocked " + counts[3], TEXT),
                                    line("Wait " + counts[1] + "  Timed " + counts[2], TEXT)));
        grid.paint(99, 9, 51, 7, "PLATFORM THREADS", summary);
    }
}
