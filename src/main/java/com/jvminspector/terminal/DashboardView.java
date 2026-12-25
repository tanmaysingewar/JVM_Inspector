package com.jvminspector.terminal;

import com.jvminspector.monitoring.MetricHistory;

import com.jvminspector.monitoring.JVMMetrics;
import com.sun.tools.attach.VirtualMachineDescriptor;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;

import java.lang.management.ThreadInfo;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Compact monochrome panels; measurements and graph history come from the sampler. */
public final class DashboardView {
    private static final AttributedStyle TEXT = AttributedStyle.DEFAULT.foreground(7);
    private static final AttributedStyle WHITE = TEXT.foreground(15).bold();
    private static final AttributedStyle GRAY = TEXT.foreground(8);
    private static final AttributedStyle SELECTED = TEXT.foreground(0).background(7).bold();
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    public List<AttributedString> picker(List<VirtualMachineDescriptor> processes,
                                         int selected, String error, int width, int height) {
        if (width < 60 || height < 24) return small(width, height);
        int columns = width - 1;
        var frame = heading("CHOOSE A JVM", "refresh 2s", columns);
        var body = new ArrayList<AttributedString>();
        body.add(line(" ↑ ↓ select  ·  Enter monitor  ·  r refresh", GRAY));
        body.add(line("", TEXT));
        body.add(line(" " + pad("APPLICATION", columns - 21) + "PROCESS ID", GRAY));
        if (error != null) {
            for (String row : wrap(error, columns - 6)) body.add(line(" " + row, WHITE));
        } else if (processes.isEmpty()) {
            body.add(line(" No other JVMs found.", WHITE));
            body.add(line(" Start a Java application, then press r to refresh.", GRAY));
        } else {
            int visible = Math.max(1, height - 13);
            int start = Math.max(0, Math.min(selected - visible / 2, processes.size() - visible));
            for (int i = start; i < Math.min(processes.size(), start + visible); i++) {
                var process = processes.get(i);
                String row = (i == selected ? " › " : "   ")
                        + pad(applicationName(process.displayName()), columns - 23) + process.id();
                body.add(line(pad(row, columns - 4), i == selected ? SELECTED : TEXT));
            }
            body.add(line("", TEXT));
            body.add(line(" Selected " + (selected + 1) + " of " + processes.size(), GRAY));
            body.add(line(" Command: " + safe(processes.get(selected).displayName()), GRAY));
        }
        frame.addAll(panel("AVAILABLE JVMS / " + processes.size() + " found", body, columns, height - 3));
        frame.add(line(pad(" ↑ ↓ Select   Enter Monitor   r Refresh   q Quit", columns), GRAY));
        return frame;
    }

    public List<AttributedString> dashboard(VirtualMachineDescriptor process, LiveJvmMonitor.State state,
                                            int width, int height) {
        return dashboard(process, state, width, height, state.threadDetails(), 0);
    }

    /** Pass null until a thread snapshot is available; offset controls the first visible row. */
    public List<AttributedString> dashboard(VirtualMachineDescriptor process, LiveJvmMonitor.State state,
                                            int width, int height, List<ThreadInfo> threadDetails, int threadOffset) {
        if (width < 60 || height < 24) return small(width, height);
        int columns = width - 1;
        String status = state.error() != null ? "STOPPED" : state.connecting() ? "CONNECTING" : "LIVE";
        var frame = heading("PID " + process.id() + " / " + applicationName(process.displayName()),
                status + (state.updatedAt() == null ? "" : " " + CLOCK.format(state.updatedAt())), columns);
        if (state.error() != null || state.connecting()) {
            var body = new ArrayList<AttributedString>();
            body.add(line("", TEXT));
            body.add(line(state.error() != null ? " MONITORING STOPPED" : " Connecting to your JVM…", WHITE));
            body.add(line("", TEXT));
            for (String row : wrap(state.error() != null ? state.error()
                    : "Waiting for the JVM connection. You can go back or quit at any time.", columns - 6)) {
                body.add(line(" " + row, TEXT));
            }
            body.add(line("", TEXT));
            if (state.updatedAt() != null) body.add(line(" Last successful update: " + CLOCK.format(state.updatedAt()), GRAY));
            body.add(line(" Press b to return to the list and choose another JVM.", GRAY));
            frame.addAll(panel("CONNECTION", body, columns, height - 3));
        } else {
            int cpuHeight = topPanelHeight(height);
            int middleHeight = middlePanelHeight();
            int detailsHeight = height - 3 - cpuHeight - middleHeight;
            int gcWidth = (columns - 1) / 5;
            var gc = gcPanel(state.metrics(), gcWidth, cpuHeight);
            var cpu = cpuPanel(state, columns - gcWidth - 1, cpuHeight);
            for (int row = 0; row < cpuHeight; row++) {
                frame.add(new AttributedStringBuilder().append(cpu.get(row))
                        .style(TEXT).append(' ').style(AttributedStyle.DEFAULT).append(gc.get(row)).toAttributedString());
            }
            int rightWidth = Math.min((columns - 1) / 2,
                    31 + Math.max(1, (state.threadDetails().size() + 5) / 6));
            int leftWidth = columns - rightWidth - 1;
            var left = memoryPanel(state, leftWidth, middleHeight);
            var right = threadPanel(state, rightWidth, middleHeight);
            for (int row = 0; row < middleHeight; row++) {
                frame.add(new AttributedStringBuilder().append(left.get(row))
                        .style(TEXT).append(' ').style(AttributedStyle.DEFAULT).append(right.get(row)).toAttributedString());
            }
            frame.addAll(threadDetailsPanel(threadDetails, threadOffset, columns, detailsHeight));
        }
        frame.add(line(pad(" ↑↓ / j k Threads   b Back to JVMs   q Quit   1s", columns), GRAY));
        return frame;
    }

    private static int topPanelHeight(int height) {
        return Math.max(8, Math.min(10, (height - 3) / 4));
    }

    private static int middlePanelHeight() {
        return 8; // Borders plus six uninterrupted matrix rows.
    }

    static int clampThreadOffset(int offset, int count, int height, int width) {
        int detailsHeight = height - 3 - topPanelHeight(height) - middlePanelHeight();
        int visible = Math.max(1, detailsHeight - 4);
        return Math.max(0, Math.min(offset, count - visible));
    }

    private List<AttributedString> cpuPanel(LiveJvmMonitor.State state, int width, int height) {
        var m = state.metrics();
        var values = state.history().stream().map(MetricHistory.Sample::cpuPercent).toList();
        double ceiling = HistoryChart.ceiling(values, 5);
        int sidebarWidth = 22;
        int graphWidth = width - sidebarWidth - 7;
        int plotHeight = height - 3;
        var graph = HistoryChart.render(values, graphWidth, plotHeight, ceiling);
        String cpu = state.cpu().isPresent() ? format("%.1f%%", state.cpu().getAsDouble())
                : m.processCpuTimeNanos() < 0 ? "N/A" : "Measuring…";
        var sidebar = List.of("CPU " + cpu, "UPTIME " + uptime(m.uptimeMillis()),
                m.availableProcessors() + " processors", "100% = all processors", "1s samples / newest →");
        var body = new ArrayList<AttributedString>();
        for (int row = 0; row < plotHeight; row++) {
            body.add(new AttributedStringBuilder().style(row == plotHeight - 1 ? GRAY : TEXT)
                    .append(graph.get(row)).style(GRAY).append("   ").style(row == 0 ? WHITE : TEXT)
                    .append(pad(row < sidebar.size() ? sidebar.get(row) : "", sidebarWidth))
                    .toAttributedString());
        }
        body.add(line(format("scale 0–%.0f%% · %d samples · newest →",
                ceiling, state.history().size()), GRAY));
        return panel("CPU HISTORY", body, width, height);
    }

    private List<AttributedString> memoryPanel(LiveJvmMonitor.State state, int width, int height) {
        var m = state.metrics();
        double percent = m.heapMaxBytes() > 0 ? 100.0 * m.heapUsedBytes() / m.heapMaxBytes() : -1;
        var body = new ArrayList<AttributedString>();
        body.add(line(width < 38
                ? compactMemory(m.heapUsedBytes()) + " / " + compactMemory(m.heapMaxBytes()) + " used/max"
                : memory(m.heapUsedBytes()) + " used / " + memory(m.heapMaxBytes()) + " max", WHITE));
        int plotWidth = Math.max(1, width - 4 - 8);
        String percentage = percent >= 0 ? format("%.1f%%", percent) : "N/A";
        body.add(new AttributedStringBuilder().style(TEXT).append(bar(percent, plotWidth))
                .style(WHITE).append(format("%8s", percentage)).toAttributedString());
        var values = state.history().stream().map(MetricHistory.Sample::heapUsedMiB).toList();
        double ceiling = HistoryChart.ceiling(values, 1);
        for (String row : HistoryChart.render(values, plotWidth, height - 6, ceiling)) {
            body.add(line(row, GRAY));
        }
        body.add(line("commit " + compactMemory(m.heapCommittedBytes()) + " · nonheap " + compactMemory(m.nonHeapUsedBytes()), TEXT));
        body.add(line(format("history 0–%.0f MiB · newest →", ceiling), GRAY));
        return panel("HEAP MEMORY", body, width, height);
    }

    private static AttributedStyle threadStyle(Thread.State state) {
        return switch (state) {
            case RUNNABLE -> TEXT.foreground(15);
            case BLOCKED -> TEXT.foreground(250).bold();
            case WAITING -> TEXT.foreground(245);
            case TIMED_WAITING -> TEXT.foreground(240);
            default -> GRAY;
        };
    }

    private List<AttributedString> threadPanel(LiveJvmMonitor.State state, int width, int height) {
        var m = state.metrics();
        var body = new ArrayList<AttributedString>();
        int inside = width - 4;
        int neededColumns = Math.max(1, (state.threadDetails().size() + 5) / 6);
        int infoWidth = Math.min(24, Math.max(10, inside - 3 - neededColumns));
        int matrixWidth = Math.max(1, inside - infoWidth - 3);
        int rows = 6;
        var threads = state.threadDetails().stream()
                .sorted(java.util.Comparator.comparing(ThreadInfo::getThreadState)
                        .thenComparingLong(ThreadInfo::getThreadId)).toList();
        int columns = Math.max(1, Math.min(matrixWidth, (threads.size() + rows - 1) / rows));
        int visible = Math.min(threads.size(), columns * rows);
        int hidden = threads.size() - visible;
        boolean compact = infoWidth < 24;
        var states = List.of(Thread.State.RUNNABLE, Thread.State.BLOCKED,
                Thread.State.WAITING, Thread.State.TIMED_WAITING);
        var labels = compact ? List.of("Run", "Block", "Wait", "Timed")
                : List.of("Runnable", "Blocked", "Waiting", "Timed waiting");
        for (int row = 0; row < rows; row++) {
            var info = new AttributedStringBuilder();
            if (row == 0) {
                info.style(WHITE).append(pad(compact ? m.livePlatformThreads() + " live"
                        : m.livePlatformThreads() + " live / " + m.peakPlatformThreads() + " peak", infoWidth));
            } else if (row == 1) {
                info.style(GRAY).append(pad(hidden > 0 ? "+" + hidden + " more"
                        : compact ? m.peakPlatformThreads() + " peak" : "Virtual threads excluded", infoWidth));
            } else {
                info.style(threadStyle(states.get(row - 2))).append('█').style(TEXT)
                        .append(pad(" " + labels.get(row - 2), infoWidth - 1));
            }
            var cells = new AttributedStringBuilder().append(info.toAttributedString())
                    .style(TEXT).append("   ").style(TEXT).append(" ".repeat(matrixWidth - columns));
            for (int column = 0; column < columns; column++) {
                int index = column * rows + row;
                if (index < visible) {
                    cells.style(threadStyle(threads.get(index).getThreadState())).append('█');
                } else {
                    cells.style(TEXT).append(' ');
                }
            }
            body.add(cells.toAttributedString());
        }
        return panel("THREADS", body, width, height);
    }

    private List<AttributedString> gcPanel(JVMMetrics metrics, int width, int height) {
        var body = new ArrayList<AttributedString>();
        int inside = width - 4;
        int capacity = (height - 3) / 2;
        int visible = Math.min(capacity, metrics.garbageCollectors().size());
        boolean spaced = height - 3 - visible * 2 >= visible - 1;
        for (int i = 0; i < visible; i++) {
            var gc = metrics.garbageCollectors().get(i);
            String name = safe(gc.name());
            if (new AttributedString(name).columnLength() > inside) {
                name = name.replace(" Generation", "").replace(" Concurrent GC", " Concurrent");
            }
            body.add(line(pad(name, inside), WHITE));
            String count = number(gc.collectionCount());
            String time = gc.collectionTimeMillis() < 0 ? "N/A" : gc.collectionTimeMillis() + " ms";
            String totals = count + " collections · " + time;
            if (totals.length() > inside) totals = count + " runs · " + time.replace(" ms", "ms");
            if (totals.length() > inside) totals = count + "/" + time.replace(" ms", "ms");
            body.add(line(pad(totals, inside), TEXT));
            if (spaced && i < visible - 1) body.add(line("", TEXT));
        }
        if (metrics.garbageCollectors().isEmpty()) body.add(line("No data", GRAY));
        int remaining = metrics.garbageCollectors().size() - visible;
        if (remaining > 0) {
            while (body.size() < height - 3) body.add(line("", TEXT));
            body.add(line("+" + remaining + " more", GRAY));
        }
        return panel(width < 23 ? "GC" : "GARBAGE COLLECTION", body, width, height);
    }

    private List<AttributedString> threadDetailsPanel(List<ThreadInfo> threads, int offset, int width, int height) {
        var body = new ArrayList<AttributedString>();
        int idWidth = 21; // All positive long IDs fit, plus column spacing.
        int stateWidth = 14;
        int nameWidth = width - 4 - idWidth - stateWidth;
        body.add(line(pad("ID", idWidth) + pad("NAME", nameWidth) + "STATE", GRAY));
        if (threads == null) {
            body.add(line("Thread details not connected yet.", GRAY));
        } else if (threads.isEmpty()) {
            body.add(line("No platform threads in this snapshot.", GRAY));
        } else {
            int visible = height - 4; // Borders, column heading, and range footer.
            int start = Math.max(0, Math.min(offset, threads.size() - visible));
            int end = Math.min(threads.size(), start + visible);
            for (int i = start; i < end; i++) {
                var thread = threads.get(i);
                body.add(line(pad(Long.toString(thread.getThreadId()), idWidth)
                        + pad(safe(thread.getThreadName()), nameWidth) + thread.getThreadState().name(), TEXT));
            }
            body.add(line("Showing " + (start + 1) + "–" + end + " of " + threads.size()
                    + " · platform threads", GRAY));
        }
        return panel("THREAD DETAILS", body, width, height);
    }

    private List<AttributedString> heading(String subtitle, String status, int width) {
        var result = new ArrayList<AttributedString>();
        result.add(new AttributedStringBuilder().style(WHITE).append(pad(" JVM INSPECTOR", width - status.length() - 1))
                .style(TEXT).append(status).append(' ').toAttributedString());
        result.add(line(pad(" " + subtitle, width), GRAY));
        return result;
    }

    static List<AttributedString> panel(String title, List<AttributedString> content, int width, int height) {
        var result = new ArrayList<AttributedString>();
        String label = " " + title + " ";
        int inside = Math.max(0, width - 2);
        var top = new AttributedStringBuilder().style(GRAY).append('┌').style(WHITE)
                .append(fit(label, inside)).style(GRAY)
                .append("─".repeat(Math.max(0, inside - Math.min(inside, new AttributedString(label).columnLength()))))
                .append('┐');
        result.add(top.toAttributedString());
        for (int row = 0; row < height - 2; row++) {
            var text = row < content.size() ? content.get(row) : AttributedString.EMPTY;
            text = text.columnSubSequence(0, Math.max(0, width - 4));
            result.add(new AttributedStringBuilder().style(GRAY).append("│ ").style(AttributedStyle.DEFAULT).append(text)
                    .style(TEXT).append(" ".repeat(Math.max(0, width - 4 - text.columnLength())))
                    .style(GRAY).append(" │").toAttributedString());
        }
        result.add(line("└" + "─".repeat(inside) + "┘", GRAY));
        return result;
    }

    private List<AttributedString> small(int width, int height) {
        return List.of(line(" JVM INSPECTOR", WHITE), line(" Enlarge terminal to 60 columns × 24 rows.", TEXT),
                        line(" q / Ctrl+C quit · b back · r refresh", GRAY)).stream()
                .limit(Math.max(0, height - 1))
                .map(row -> row.columnSubSequence(0, Math.max(0, width - 1))).toList();
    }

    private static AttributedString line(String text, AttributedStyle style) { return new AttributedString(text, style); }

    static String applicationName(String command) {
        String clean = safe(command).strip();
        if (clean.isEmpty()) return "Java application (name unavailable)";
        String executable = clean.split("\\s+", 2)[0];
        if (executable.equals("com.intellij.idea.Main")) return "IntelliJ IDEA";
        if (executable.contains("RemoteMavenServer")) return "Maven server (IntelliJ)";
        if (executable.contains("/")) executable = executable.substring(executable.lastIndexOf('/') + 1);
        return executable;
    }

    private static String safe(String value) { return value == null ? "" : value.replaceAll("\\p{Cntrl}", " "); }
    private static String fit(String value, int width) {
        return new AttributedString(value).columnSubSequence(0, Math.max(0, width)).toString();
    }
    private static String pad(String value, int columns) {
        var text = new AttributedString(value);
        if (text.columnLength() > columns) return fit(value, Math.max(0, columns - 1)) + "…";
        return value + " ".repeat(Math.max(0, columns - text.columnLength()));
    }
    private static List<String> wrap(String text, int width) {
        var lines = new ArrayList<String>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && line.length() + word.length() + 1 > width) {
                lines.add(line.toString()); line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }
    private static String memory(long bytes) { return bytes < 0 ? "N/A" : format("%.1f MiB", bytes / 1048576.0); }
    private static String compactMemory(long bytes) { return bytes < 0 ? "N/A" : format("%.0fM", bytes / 1048576.0); }
    private static String number(long value) { return value < 0 ? "N/A" : Long.toString(value); }
    private static String format(String template, Object... args) { return String.format(Locale.ROOT, template, args); }
    public static String uptime(long millis) {
        long seconds = millis / 1000;
        return seconds >= 3600 ? format("%dh %02dm %02ds", seconds / 3600, seconds / 60 % 60, seconds % 60)
                : format("%dm %02ds", seconds / 60, seconds % 60);
    }
    private static String bar(double percentage, int width) {
        if (percentage < 0) return "░".repeat(width);
        int used = (int) Math.round(Math.clamp(percentage, 0, 100) / 100 * width);
        return "█".repeat(used) + "░".repeat(width - used);
    }
}
