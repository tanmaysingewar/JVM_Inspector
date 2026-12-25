package com.jvminspector.terminal.tabs;

import com.jvminspector.features.profiling.Profile;
import static com.jvminspector.terminal.InspectorGrid.*;
import static com.jvminspector.features.profiling.Profile.*;

import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;

import java.util.*;

/** CPU and allocation profiling, including the shared allocation-site selection. */
public final class ProfilingTab extends SampledTab {
    private boolean allocation, flame;
    private List<String> focus = List.of(), cursor = List.of();
    private Profile profile;
    private Node node;

    @Override
    public void reset() {
        super.reset();
        flame = allocation = false;
        profile = null;
        node = null;
        focus = cursor = List.of();
    }

    @Override
    public boolean back() {
        if (!flame) return false;
        if (!focus.isEmpty()) {
            focus = focus.subList(0, focus.size() - 1);
            cursor = focus;
        } else flame = false;
        return true;
    }

    public void openAllocation(Site selected) {
        allocation = true;
        site = selected;
        group = selected.name();
        index = source = 0;
    }

    public boolean handle(int k, boolean enter, int delta, int horizontal) {
        if (k == 'a' || k == 'c' || k == 'm') {
            allocation = k == 'a' || (k == 'm' && !allocation);
            if (k != 'm') flame = false;
            index = source = 0;
            site = null;
            group = null;
            focus = cursor = List.of();
            return true;
        }
        if (k == 'f') {
            flame = true;
            focus = cursor = List.of();
            return true;
        }
        if (flame) {
            if (k == 'r') focus = cursor = List.of();
            else if (node != null) {
                if (enter) focus = cursor = node.path();
                else if (delta > 0 && node.path().size() > focus.size())
                    cursor = node.parent().path();
                else if (delta < 0 && !node.children().isEmpty())
                    cursor =
                            node.children().stream()
                                    .max(Comparator.comparingLong(n -> n.value()))
                                    .orElseThrow()
                                    .path();
                else if (horizontal != 0
                        && node.parent() != null
                        && node.path().size() > focus.size()) {
                    var siblings = new ArrayList<>(node.parent().children());
                    cursor =
                            siblings.get(
                                            Math.floorMod(
                                                    siblings.indexOf(node) + horizontal,
                                                    siblings.size()))
                                    .path();
                }
            }
            return true;
        }
        if (enter && site != null) {
            flame = true;
            cursor = site.path();
            focus = cursor.subList(0, cursor.size() - 1);
            return true;
        }
        return false;
    }

    @Override
    protected void render() {
        profile = new Profile(data.feed().samples(), data.now() / 1000, allocation);
        hint = "C CPU   A Allocations   F Flame   ↑↓ Select   Enter Zoom";
        modes(
                new String[] {"C  CPU", "A  Allocations", "F  Flame graph"},
                flame ? 2 : allocation ? 1 : 0,
                "Rolling 30s    ·    All threads");
        var waiting =
                List.of(
                        "Waiting for JFR samples in the last 30 seconds…",
                        "Idle workloads may produce no samples.");
        String title =
                allocation ? "ALLOCATION SITES  /  ESTIMATED" : "CPU HOTSPOTS  /  SELF SAMPLES";
        String lower = allocation ? "TOP ALLOCATED TYPES" : "TOP CALL PATHS  /  INCLUSIVE";
        String shareTitle = allocation ? "ALLOCATION RATE" : "SAMPLE SHARE";
        if (profile.total() == 0) {
            site = null;
            node = null;
            count = 0;
            if (flame) {
                grid.panel(
                        1,
                        3,
                        149,
                        22,
                        (allocation ? "ALLOCATION" : "CPU") + " FLAME GRAPH",
                        waiting);
                grid.panel(1, 26, 149, 5, "FRAME DETAILS", List.of());
            } else
                profilePanels(title, waiting, List.of(), lower, List.of(), shareTitle, List.of());
            return;
        }
        if (flame) {
            graph();
            return;
        }
        int seconds = data.feed().seconds();
        double rateDivisor = seconds * 1048576.0;
        var values = profile.methods();
        var keys = ranked(values);
        int n = grid.inside(3, 20) - 3;
        var selection = select(profile, values, keys, n, Site::name);
        int first = selection.first();
        long total = profile.total();
        var stack = stack(profile, grid.inside(3, 20), selection.sites().size(), false);
        var rows = new ArrayList<String>();
        rows.add(
                profile.units(total)
                        + "    "
                        + (allocation
                                ? fmt(
                                        "%.1f MiB/s average    ·    Allocated in last 30s",
                                        total / rateDivisor)
                                : "Leaf method at sample time    ·    Ranked by sample count"));
        rows.add("");
        rows.add(
                fmt(
                        "!%-40s%-16s%-10sRELATIVE WEIGHT",
                        "  METHOD",
                        allocation ? "TYPE" : "SAMPLES",
                        allocation ? "MiB" : "SELF %"));
        for (int i = first; i < Math.min(first + n, keys.size()); i++) {
            String key = keys.get(i), prefix = i == index ? "> " : "  ";
            long value = values.get(key);
            String type =
                    allocation
                            ? profile.sites().keySet().stream()
                                    .filter(s -> s.name().equals(key))
                                    .map(Site::type)
                                    .distinct()
                                    .limit(2)
                                    .reduce((a, b) -> "Multiple")
                                    .orElse("—")
                            : Long.toString(value);
            rows.add(
                    fmt(
                            "%s%-38.37s%-16.15s%-10s%s",
                            prefix,
                            shortName(key),
                            type,
                            allocation ? fmt("%.2f", value / 1048576.0) : share(value, total),
                            bar(value, values.get(keys.getFirst()), 25)));
        }

        var list = new ArrayList<String>();
        var top = allocation ? profile.types() : new TreeMap<String, Long>();
        if (!allocation)
            for (var child : profile.root().children()) top.put(child.name(), child.value());
        for (var k : ranked(top).stream().limit(4).toList())
            list.add(
                    fmt(
                            "%-33.32s%s   %-16s%s",
                            k,
                            bar(top.get(k), total, 32),
                            profile.units(top.get(k)),
                            share(top.get(k), total)));
        var metric =
                List.of(
                        "#"
                                + (allocation
                                        ? fmt("%.2f MiB/s", values.get(group) / rateDivisor)
                                        : share(values.get(group), total))
                                + "   for selected method",
                        "",
                        allocation
                                ? "Allocation counts new bytes, including"
                                : "Self samples count the top stack frame.",
                        allocation
                                ? "objects already collected by the GC."
                                : "They do not measure total machine CPU.");
        profilePanels(title, rows, stack, lower, list, shareTitle, metric);
    }

    private void profilePanels(
            String title,
            List<String> rows,
            List<String> stack,
            String lower,
            List<String> list,
            String shareTitle,
            List<String> metric) {
        grid.panel(1, 3, 96, 20, title, rows);
        grid.panel(99, 3, 51, 20, "SELECTED STACK", stack);
        grid.panel(1, 24, 96, 7, lower, list);
        grid.panel(99, 24, 51, 7, shareTitle, metric);
    }

    private void graph() {
        hint = "M Metric    ↑↓ Depth    ←→ Sibling    Enter Zoom    R Reset";
        Node root = profile.find(focus);
        focus = root.path();
        node = profile.find(cursor);
        if (node.path().size() < focus.size()
                || !node.path().subList(0, focus.size()).equals(focus)) node = root;
        cursor = node.path();
        int levels = (grid.inside(3, 22) - 2) / 2;
        int offset = Math.max(0, cursor.size() - focus.size() - levels + 1);
        var rows = new AttributedStringBuilder[levels];
        Arrays.setAll(rows, i -> new AttributedStringBuilder());
        layer(root, 0, width - 4, -offset, rows);
        var body = new ArrayList<AttributedString>();
        for (var row : rows) {
            var frame = row.toAttributedString();
            body.addFirst(frame);
            var fill = new AttributedStringBuilder();
            for (int i = 0; i < frame.length(); i++) fill.style(frame.styleAt(i)).append(' ');
            body.addFirst(fill.toAttributedString());
        }
        body.addFirst(AttributedString.EMPTY);
        body.addFirst(
                line(
                        profile.units(root.value())
                                + "   Scope   /   "
                                + root.name()
                                + "   "
                                + share(root.value(), profile.total()),
                        MINT));
        grid.paint(1, 3, 149, 22, (allocation ? "ALLOCATION" : "CPU") + " FLAME GRAPH", body);
        grid.panel(
                1,
                26,
                149,
                5,
                "FRAME DETAILS",
                List.of(
                        "#" + node.name(),
                        "Inclusive "
                                + profile.units(node.value())
                                + "   Self "
                                + profile.units(node.self())
                                + "   "
                                + share(node.value(), profile.total())
                                + " of all",
                        node.parent() == null ? "All threads" : "Caller " + node.parent().name()));
    }

    private static final int[] CPU_COLORS = {
        0xc95f56, 0xe47558, 0xeb8855, 0xf4a052, 0xf8bc62, 0xf7d77b, 0xfbe999
    };
    private static final int[] ALLOC_COLORS = {
        0x5686ad, 0x639fbb, 0x67bdc8, 0x70d7c3, 0x9ce4bc, 0xbceba8, 0xdef2bb
    };

    private void layer(Node n, int x, int span, int depth, AttributedStringBuilder[] rows) {
        if (depth >= rows.length || span <= 0) return;
        if (depth >= 0) {
            var row = rows[depth];
            row.style(TEXT).append(" ".repeat(Math.max(0, x - row.columnLength())));
            int[] colors = allocation ? ALLOC_COLORS : CPU_COLORS;
            var style =
                    TEXT.backgroundRgb(
                                    colors[
                                            Math.min(
                                                    6,
                                                    depth + Math.floorMod(n.name().hashCode(), 2))])
                            .foregroundRgb(0x201e1b)
                            .bold();
            if (n == node && n.parent() != null) style = style.backgroundRgb(0xf1f3f4);
            int space = Math.max(1, span - 1);
            String name = shortName(n.name());
            if (name.length() > space) name = name.substring(name.lastIndexOf('.') + 1);
            var label = line(name, style).columnSubSequence(0, space);
            int padding = space - label.columnLength();
            row.style(style)
                    .append(" ".repeat(padding / 2))
                    .append(label)
                    .style(style)
                    .append(" ".repeat(padding - padding / 2));
        }
        long sum = 0;
        int left = x;
        for (Node child : n.children()) {
            sum += child.value();
            int end = x + (int) Math.round(1.0 * span * sum / n.value());
            layer(child, left, end - left, depth + 1, rows);
            left = end;
        }
    }
}
