package com.jvminspector.terminal.tabs;

import com.jvminspector.monitoring.MetricHistory;

import static com.jvminspector.terminal.InspectorGrid.*;

import com.jvminspector.terminal.Diagnostics;
import com.jvminspector.terminal.HistoryChart;
import com.jvminspector.terminal.InspectorGrid;
import com.jvminspector.terminal.LiveJvmMonitor;

import org.jline.utils.*;

import java.time.*;
import java.util.*;

/** Shared drawing and selection helpers for the dashboard tabs. */
public abstract class TabView {
    protected InspectorGrid grid;
    protected Diagnostics.Data data;
    protected LiveJvmMonitor.State state;
    protected int tab, width;
    protected int index, scroll, count;
    protected String hint;

    public final String draw(int tab, InspectorGrid grid, LiveJvmMonitor.State state,
            Diagnostics.Data data, int width) {
        this.tab = tab;
        this.grid = grid;
        this.data = data;
        this.state = state;
        this.width = width;
        hint = "";
        render();
        return hint;
    }

    protected abstract void render();

    public void reset() {
        index = scroll = count = 0;
    }

    public boolean back() {
        return false;
    }

    public void move(int delta) {
        if (delta != 0) index = Math.clamp(index + delta, 0, Math.max(0, count - 1));
    }

    protected void scroll(int delta) {
        scroll = Math.max(0, scroll + delta);
    }

    public static String clean(String s) {
        return s.replaceAll("[\\p{Cc}\\p{Cf}]", " ");
    }

    protected static String fmt(String f, Object... args) {
        return String.format(Locale.ROOT, f, args);
    }

    protected static String mib(long n) {
        return n < 0 ? "—" : fmt("%.1f", n / 1048576.0);
    }

    public static String share(long n, long total) {
        return total == 0 ? "—" : fmt("%.1f%%", 100.0 * n / total);
    }

    public static String clock(long ms) {
        return Instant.ofEpochMilli(ms)
                .atZone(ZoneId.systemDefault())
                .toLocalTime()
                .withNano(0)
                .toString();
    }

    public static String bar(long value, long total, int length) {
        int used = total <= 0 ? 0 : Math.clamp(Math.round(1.0 * length * value / total), 0, length);
        return "█".repeat(used) + "░".repeat(length - used);
    }

    protected int start(int size, int rows) {
        count = size;
        index = Math.clamp(index, 0, Math.max(0, size - 1));
        return Math.clamp(index - rows / 2, 0, Math.max(0, size - rows));
    }

    protected List<String> window(List<String> rows, int n) {
        int first = start(rows.size(), n);
        var out = new ArrayList<String>();
        for (int i = first; i < Math.min(first + n, rows.size()); i++)
            out.add((i == index ? "> " : "  ") + rows.get(i));
        return out;
    }

    protected List<String> scrolled(List<String> rows, int n) {
        scroll = Math.min(scroll, Math.max(0, rows.size() - n));
        return rows.subList(scroll, rows.size());
    }

    protected void modes(String[] labels, int active, String note) {
        var row = new AttributedStringBuilder();
        for (int i = 0; i < labels.length; i++) {
            if (i > 0) row.style(TEXT).append("  ");
            row.style(i == active ? grid.selection : TEXT).append(" " + labels[i] + " ");
        }
        grid.strip(3, row.toAttributedString(), line(note, DIM));
    }

    // Each column represents a time bucket. Keep missing samples blank on the left.
    protected static List<String> chart(
            List<Double> values, int period, int w, int h, double max, String color) {
        var result = new ArrayList<String>();
        for (int y = h - 1; y >= 0; y--) {
            var row = new StringBuilder(color);
            for (int x = 0; x < w; x++) {
                int i = values.size() - period + ((x + 1) * period - 1) / w;
                double v = i < 0 ? 0 : values.get(i);
                row.append(" ▁▂▃▄▅▆▇█".charAt(Math.clamp(Math.round((v * h / max - y) * 8), 0, 8)));
            }
            result.add(row.toString());
        }
        return result;
    }

    protected List<String> history(int w, int h) {
        var values = state.history().stream().map(MetricHistory.Sample::heapUsedMiB).toList();
        return chart(values, 60, w, h, HistoryChart.ceiling(values, 1), "~");
    }

}
