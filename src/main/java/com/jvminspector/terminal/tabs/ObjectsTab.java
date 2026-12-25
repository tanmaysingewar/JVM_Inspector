package com.jvminspector.terminal.tabs;

import static com.jvminspector.features.profiling.Profile.shortName;

import com.jvminspector.terminal.HistoryChart;
import com.jvminspector.terminal.InspectorGrid;
import com.jvminspector.features.objects.AllocationSummary;
import com.jvminspector.features.profiling.Profile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Allocation-by-type rendering for the Objects tab. */
public final class ObjectsTab extends SampledTab {
    public Profile.Site selectedSite() {
        return site;
    }

    @Override
    protected void render() {
        hint = "↑↓ Type   ←→ Source   Enter Profile";
        var allocations = AllocationSummary.from(data.feed(), data.now() / 1000);
        var profile = allocations.profile();
        long total = profile.total();
        if (total == 0) {
            site = null;
            count = 0;
            panels(
                    grid,
                    List.of(
                            "Waiting for JFR samples in the last 30 seconds…",
                            "Idle workloads may produce no samples."),
                    List.of(), List.of(), List.of(), List.of(), "");
            return;
        }

        var values = profile.types();
        var keys = allocations.rankedTypes();
        int n = grid.inside(10, 12) - 2;
        var selection = select(profile, values, keys, n, Profile.Site::type);
        int first = selection.first();
        var sites = selection.sites();
        var stack = stack(profile, grid.inside(10, 21), sites.size(), true);
        var rows = new ArrayList<String>();
        rows.add("!  Type                 30s total     Mean rate        Share    Distribution");
        rows.add("");
        for (int i = first; i < Math.min(first + n, keys.size()); i++) {
            String key = keys.get(i), prefix = i == index ? "> " : "  ";
            long value = values.get(key);
            rows.add(
                    fmt(
                            "%s%-21.20s%-14s%-17s%-10s%s",
                            prefix,
                            key,
                            profile.units(value),
                            fmt("%.2f MiB/s", allocations.averageMiBPerSecond(value)),
                            share(value, total),
                            bar(value, total, 25)));
        }

        var list = new ArrayList<String>();
        var rates = allocations.ratesMiBPerSecond();
        var plot =
                new ArrayList<>(
                        List.of(
                                fmt(
                                        "~%.2f MiB/s now       %.2f MiB/s mean       %.2f MiB/s"
                                                + " peak",
                                        rates.getLast(),
                                        allocations.averageMiBPerSecond(total),
                                        Collections.max(rates))));
        plot.addAll(
                chart(
                        rates,
                        30,
                        grid.span(1, 94) - 5,
                        grid.inside(1, 8) - 1,
                        HistoryChart.ceiling(rates, .1),
                        "~"));
        var summary =
                List.of(
                        "Total allocated    " + profile.units(total),
                        "Largest type       " + keys.getFirst(),
                        "Share              " + share(values.get(keys.getFirst()), total),
                        "Types              " + keys.size(),
                        "",
                        "!Estimated · includes reclaimed objects");
        list.add(
                "!  Method                               Allocated      Share of type  "
                        + " Distribution");
        list.add("");
        int limit = Math.max(1, grid.inside(23, 8) - 2), from = Math.max(0, source - limit + 1);
        for (int i = from; i < Math.min(from + limit, sites.size()); i++) {
            var s = sites.get(i);
            long amount = profile.weight(s);
            list.add(
                    fmt(
                            "%s%-37.36s%-15s%-16s%s",
                            i == source ? "> " : "  ",
                            shortName(s.name()),
                            profile.units(amount),
                            share(amount, values.get(group)),
                            bar(amount, values.get(group), 18)));
        }
        panels(grid, plot, summary, rows, stack, list, group);
    }

    private static void panels(
            InspectorGrid grid,
            List<String> plot,
            List<String> summary,
            List<String> rows,
            List<String> stack,
            List<String> list,
            String name) {
        grid.panel(1, 1, 94, 8, "ALLOCATION RATE  /  LAST 30 SECONDS", plot);
        grid.panel(97, 1, 53, 8, "ALLOCATION SUMMARY", summary);
        grid.panel(1, 10, 94, 12, "ALLOCATIONS BY TYPE", rows);
        grid.panel(1, 23, 94, 8, "SOURCES  /  " + name, list);
        grid.panel(97, 10, 53, 21, "ALLOCATION STACK", stack);
    }
}
