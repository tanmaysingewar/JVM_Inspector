package com.jvminspector.terminal;

import com.jvminspector.monitoring.MetricHistory;

import com.jvminspector.monitoring.JVMMetrics;
import com.sun.tools.attach.VirtualMachineDescriptor;
import org.jline.utils.AttributedString;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;
import java.util.OptionalDouble;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class DashboardViewTest {
    private final DashboardView view = new DashboardView();
    private final VirtualMachineDescriptor process = process("42", "demo.Example");

    private static VirtualMachineDescriptor process(String pid, String name) {
        return new VirtualMachineDescriptor(com.sun.tools.attach.spi.AttachProvider.providers().getFirst(), pid, name);
    }

    private static JVMMetrics metrics(long maximum) {
        return new JVMMetrics(1, 3_661_000, 104_857_600, 209_715_200, maximum,
                52_428_800, 1_000, 8, 10, 15,
                List.of(new JVMMetrics.GarbageCollectorMetrics("G1 Young Generation", 4, 12),
                        new JVMMetrics.GarbageCollectorMetrics("G1 Concurrent GC", -1, -1)));
    }

    private static String text(List<AttributedString> lines) {
        return String.join("\n", lines.stream().map(AttributedString::toString).toList());
    }

    @Test
    void liveDashboardExplainsMetricsAndKeepsNavigationVisible() {
        var state = new LiveJvmMonitor.State(metrics(419_430_400), OptionalDouble.of(12.5), LocalTime.NOON, null);
        var frame = view.dashboard(process, state, 180, 32);
        String text = text(frame);
        assertAll(
                () -> assertTrue(text.contains("12.5%")),
                () -> assertTrue(text.contains("1h 01m 01s")),
                () -> assertTrue(text.contains("25.0%")),
                () -> assertTrue(text.contains("100.0 MiB used / 400.0 MiB max")),
                () -> assertTrue(text.contains("Virtual threads excluded")),
                () -> assertTrue(text.contains("G1 Young Generation")),
                () -> assertTrue(text.contains("4 collections · 12 ms")),
                () -> assertTrue(text.contains("G1 Concurrent GC")),
                () -> assertTrue(text.contains("N/A collections · N/A")),
                () -> assertTrue(text.contains("Back to JVMs")),
                () -> assertEquals(32, frame.size()));
    }

    @Test
    void unknownMemoryAndFirstCpuSampleAreNotDisplayedAsZero() {
        var state = new LiveJvmMonitor.State(metrics(-1), OptionalDouble.empty(), LocalTime.NOON, null);
        String text = text(view.dashboard(process, state, 80, 24));
        assertTrue(text.contains("Measuring…"));
        assertTrue(text.contains("N/A"));
        assertTrue(text.contains("N/A max"));
        assertFalse(text.contains("NaN"));
        assertFalse(text.contains("Infinity"));
    }

    @Test
    void disconnectedDashboardShowsRecoveryInsteadOfStaleLiveValues() {
        var state = new LiveJvmMonitor.State(metrics(419_430_400), OptionalDouble.of(12.5), LocalTime.NOON,
                "Connection lost or unavailable. The JVM may have stopped or restricted access.");
        String text = text(view.dashboard(process, state, 60, 24));
        assertTrue(text.contains("MONITORING STOPPED"));
        assertTrue(text.contains("restricted access."));
        assertTrue(text.contains("Press b"));
        assertFalse(text.contains("● LIVE"));
        assertFalse(text.contains("12.5%"));
    }

    @Test
    void selectionScrollsToKeepChosenProcessVisible() {
        var processes = IntStream.range(0, 50).mapToObj(i -> process(Integer.toString(i + 1), "demo.App" + i)).toList();
        String text = text(view.picker(processes, 49, null, 80, 24));
        assertTrue(text.contains("App49"));
        assertTrue(text.contains("Selected 50 of 50"));
        assertTrue(text.contains("Enter Monitor"));
        assertFalse(text.contains("demo.App0 "));
    }

    @Test
    void emptyDiscoveryAndConnectionProgressHaveClearInstructions() {
        String picker = text(view.picker(List.of(), 0, null, 80, 24));
        assertTrue(picker.contains("No other JVMs found"));
        assertTrue(picker.contains("press r"));
        String dashboard = text(view.dashboard(process,
                new LiveJvmMonitor.State(null, OptionalDouble.empty(), null, null), 80, 24));
        assertTrue(dashboard.contains("Connecting"));
        assertTrue(dashboard.contains("Back to JVMs"));
    }

    @Test
    void framesStayWithinTerminalBoundsIncludingNarrowAndShortWindows() {
        for (int width : new int[]{1, 20, 59, 60, 80, 120}) {
            for (int height : new int[]{1, 5, 23, 24, 40}) {
                var state = new LiveJvmMonitor.State(metrics(419_430_400), OptionalDouble.of(12.5), LocalTime.NOON, null);
                for (var frame : List.of(view.dashboard(process, state, width, height),
                        view.picker(List.of(process), 0, null, width, height))) {
                    assertTrue(frame.size() <= height, "height " + height);
                    if (width >= 60 && height >= 24) assertEquals(height, frame.size());
                    for (var line : frame) assertTrue(line.columnLength() < width, "width " + width);
                }
            }
        }
    }

    @Test
    void garbageCollectorsFitAtMinimumSizeOrHaveAVisibleOverflowNotice() {
        for (int count : new int[]{3, 6}) {
            var collectors = IntStream.range(0, count)
                    .mapToObj(i -> new JVMMetrics.GarbageCollectorMetrics("Collector " + i, i, i)).toList();
            var m = new JVMMetrics(0, 1000, 100, 200, 400, 50, 10, 8, 2, 3, collectors);
            String text = text(view.dashboard(process,
                    new LiveJvmMonitor.State(m, OptionalDouble.empty(), LocalTime.NOON, null), 60, 24));
            assertTrue(text.contains("Collec…"));
            assertTrue(text.contains("+" + (count - 2) + " more"));
            assertTrue(text.contains("q Quit"));
        }
    }

    @Test
    void garbageCollectionLabelsTotalsAndSeparatesCollectorsWhenSpaceAllows() {
        var state = new LiveJvmMonitor.State(metrics(419_430_400), OptionalDouble.empty(), LocalTime.NOON, null);
        var frame = view.dashboard(process, state, 180, 40);
        int gcStart = 179 - 178 / 5;
        var gcRows = frame.stream().map(row -> row.toString().substring(gcStart)).toList();
        int first = IntStream.range(0, gcRows.size())
                .filter(i -> gcRows.get(i).contains("G1 Young Generation")).findFirst().orElseThrow();
        assertTrue(gcRows.get(first + 1).contains("4 collections · 12 ms"));
        assertEquals("│" + " ".repeat(33) + "│", gcRows.get(first + 2));
        assertTrue(gcRows.get(first + 3).contains("G1 Concurrent GC"));
        assertFalse(String.join("\n", gcRows).contains("Lifetime totals"));
    }

    @Test
    void gcOccupiesRightFifthAndDetailsReplaceBottomPanel() {
        var state = new LiveJvmMonitor.State(metrics(419_430_400), OptionalDouble.of(12.5), LocalTime.NOON, null);
        var frame = view.dashboard(process, state, 180, 32);
        int gcWidth = (178 / 5);
        int cpuWidth = 179 - gcWidth - 1;
        assertEquals('┐', frame.get(2).charAt(cpuWidth - 1));
        assertEquals('┌', frame.get(2).charAt(cpuWidth + 1));
        assertTrue(frame.get(2).toString().indexOf("CPU HISTORY")
                < frame.get(2).toString().indexOf("GARBAGE COLLECTION"));
        assertTrue(frame.get(2).toString().contains("CPU HISTORY"));
        String output = text(frame);
        assertTrue(output.indexOf("THREAD DETAILS") > output.indexOf("HEAP MEMORY"));
        assertTrue(output.contains("No platform threads in this snapshot."));
    }

    @Test
    void threadTableRendersSnapshotAndClampsScrollAfterThreadsDisappear() {
        var info = java.lang.management.ManagementFactory.getThreadMXBean()
                .getThreadInfo(Thread.currentThread().threadId());
        var threads = java.util.Collections.nCopies(20, info);
        var state = new LiveJvmMonitor.State(metrics(419_430_400), OptionalDouble.empty(), LocalTime.NOON, null);
        for (int width : new int[]{60, 80, 180}) {
            var frame = view.dashboard(process, state, width, 24, threads, 999);
            String output = text(frame);
            assertTrue(output.contains("Showing 20–20 of 20"));
            assertTrue(output.contains(info.getThreadState().name()));
            assertEquals(24, frame.size());
            for (var row : frame) assertTrue(row.columnLength() < width);
        }
        assertTrue(text(view.dashboard(process, state, 80, 24, List.of(), 999))
                .contains("No platform threads in this snapshot."));
    }

    @Test
    void defaultDashboardUsesThreadSnapshotPublishedBySampler() throws Exception {
        var collector = new com.jvminspector.monitoring.MetricsCollector(
                java.lang.management.ManagementFactory.getPlatformMBeanServer());
        var threads = collector.collectThreadDetails();
        assertFalse(threads.isEmpty());
        for (int i = 1; i < threads.size(); i++) {
            assertTrue(threads.get(i - 1).getThreadId() < threads.get(i).getThreadId());
        }
        var state = new LiveJvmMonitor.State(metrics(419_430_400), OptionalDouble.empty(),
                LocalTime.NOON, null, List.of(), threads);
        String output = text(view.dashboard(process, state, 180, 40));
        assertTrue(output.contains(threads.getFirst().getThreadName()));
        assertTrue(output.contains(" of " + threads.size()));
        assertFalse(output.contains("not connected"));
        assertThrows(UnsupportedOperationException.class, () -> state.threadDetails().clear());
    }

    @Test
    void compactChartsGiveRemainingHeightToThreadDetails() {
        var state = new LiveJvmMonitor.State(metrics(419_430_400), OptionalDouble.empty(), LocalTime.NOON, null);
        var frame = view.dashboard(process, state, 180, 40);
        assertTrue(frame.get(2).toString().contains("CPU HISTORY"));
        assertTrue(frame.get(11).toString().contains("HEAP MEMORY"));
        assertTrue(frame.get(19).toString().contains("THREAD DETAILS"));
        assertEquals(40, frame.size());
    }

    @Test
    void grayscaleMatrixFitsItsPanelBesideRestoredHeapGraph() {
        var info = java.lang.management.ManagementFactory.getThreadMXBean()
                .getThreadInfo(Thread.currentThread().threadId());
        var state = new LiveJvmMonitor.State(metrics(419_430_400), OptionalDouble.empty(),
                LocalTime.NOON, null, List.of(new MetricHistory.Sample(1, 100, 10)),
                java.util.Collections.nCopies(200, info));
        var frame = view.dashboard(process, state, 180, 40);
        int cells = 0;
        int threadStart = frame.get(11).toString().lastIndexOf('┌');
        assertEquals(114, threadStart); // 65 columns for info, padding, and 34 matrix columns.
        for (int row = 12; row < 18; row++) {
            assertEquals("   ", frame.get(row).columnSubSequence(threadStart + 26, threadStart + 29).toString());
            var matrix = frame.get(row).columnSubSequence(threadStart + 29, 177);
            cells += (int) matrix.toString().chars().filter(c -> c == '█').count();
            for (int i = 0; i < matrix.length(); i++) {
                if (matrix.charAt(i) == '█') assertEquals(
                        org.jline.utils.AttributedStyle.DEFAULT.foreground(15), matrix.styleAt(i));
            }
        }
        assertEquals(200, cells);
        assertTrue(frame.get(14).columnSubSequence(0, threadStart).toString()
                .codePoints().anyMatch(c -> c >= 0x2800 && c <= 0x28ff));
        String meter = frame.get(13).columnSubSequence(0, threadStart - 1).toString();
        String graph = frame.get(14).columnSubSequence(0, threadStart - 1).toString();
        int graphEdge = -1;
        for (int i = 0; i < graph.length(); i++) {
            if (graph.charAt(i) >= 0x2800 && graph.charAt(i) <= 0x28ff) graphEdge = i;
        }
        assertEquals(meter.lastIndexOf('░'), graphEdge);
        assertTrue(meter.contains("25.0%"));
        assertTrue(text(frame).contains("MiB · newest"));
        assertTrue(frame.get(12).toString().contains("█".repeat(34)));
        assertTrue(frame.get(14).toString().contains("█ Runnable"));
        assertTrue(frame.get(17).toString().contains("█ Timed waiting"));
        assertTrue(frame.get(19).toString().contains("THREAD DETAILS"));
        assertFalse(text(frame).contains(" more"));
        assertEquals(40, frame.size());
        var small = view.dashboard(process, state, 60, 24);
        assertTrue(text(small).contains("+128 more"));
        for (var row : small) assertTrue(row.columnLength() < 60);
    }

    @Test
    void threadScrollRemainsInBoundsWhenWindowGrowsOrThreadsDisappear() {
        assertEquals(19, DashboardView.clampThreadOffset(99, 20, 24, 180));
        assertEquals(4, DashboardView.clampThreadOffset(18, 20, 40, 180));
        assertEquals(0, DashboardView.clampThreadOffset(15, 1, 40, 180));
        assertEquals(0, DashboardView.clampThreadOffset(15, 0, 24, 180));
        assertEquals(0, DashboardView.clampThreadOffset(-1, 20, 24, 180));
    }

    @Test
    void processNamesCannotInjectTerminalControlCodes() {
        var hostile = process("42", "demo.App\u001b[31m\nspoof");
        String text = text(view.picker(List.of(hostile), 0, null, 80, 24));
        assertFalse(text.contains("\u001b"));
        assertFalse(text.contains("\nspoof"));
        assertEquals("IntelliJ IDEA", DashboardView.applicationName("com.intellij.idea.Main"));
        assertEquals("Maven server (IntelliJ)", DashboardView.applicationName("org.jetbrains.idea.maven.server.RemoteMavenServer36"));
    }
}
