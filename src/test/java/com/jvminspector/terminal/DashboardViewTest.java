package com.jvminspector.terminal;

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
        var frame = view.dashboard(process, state, 80, 24);
        String text = text(frame);
        assertAll(
                () -> assertTrue(text.contains("12.5%")),
                () -> assertTrue(text.contains("1h 01m 01s")),
                () -> assertTrue(text.contains("25.0%")),
                () -> assertTrue(text.contains("100.0 MiB used / 400.0 MiB max")),
                () -> assertTrue(text.contains("Virtual threads excluded")),
                () -> assertTrue(text.matches("(?s).*G1 Young Generation\\s+4\\s+12 ms.*")),
                () -> assertTrue(text.matches("(?s).*G1 Concurrent GC\\s+N/A\\s+N/A.*")),
                () -> assertTrue(text.contains("Back to JVMs")),
                () -> assertEquals(24, frame.size()));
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
            assertTrue(text.contains("Collector 0"));
            if (count == 3) assertTrue(text.contains("Collector 2"));
            else assertTrue(text.contains("+ 4 more collectors"));
            assertTrue(text.contains("q Quit"));
        }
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
