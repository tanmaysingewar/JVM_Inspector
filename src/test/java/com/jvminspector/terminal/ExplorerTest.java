package com.jvminspector.terminal;

import com.jvminspector.terminal.tabs.TabView;
import com.jvminspector.features.jfr.FlightFeed;
import com.jvminspector.monitoring.MetricHistory;

import static org.junit.jupiter.api.Assertions.*;

import com.jvminspector.monitoring.JVMMetrics;
import com.jvminspector.features.classes.ClassDiagnostics;
import com.jvminspector.features.classes.ClassIndex;
import com.jvminspector.features.jvm.JvmDetails;
import com.jvminspector.features.jvm.ObjectLayoutEstimate;
import com.jvminspector.features.profiling.Profile;
import com.sun.tools.attach.VirtualMachineDescriptor;
import com.sun.tools.attach.spi.AttachProvider;

import org.jline.utils.*;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.time.LocalTime;
import java.util.*;

class ExplorerTest {
    private final Explorer ui = new Explorer();
    private final VirtualMachineDescriptor target =
            new VirtualMachineDescriptor(AttachProvider.providers().getFirst(), "42", "test.App");
    private final FlightFeed.Sample cpu =
            new FlightFeed.Sample(100, "", 1, List.of("App.start", "App.run"), "main");
    private final FlightFeed.Sample bytes =
            new FlightFeed.Sample(98, "byte[]", 1024, List.of("App.start", "App.allocate"), "main");
    private final List<FlightFeed.Sample> samples = List.of(cpu, bytes);
    private final ClassIndex index =
            ClassIndex.parse(
                    """
                    +-- <bootstrap>
                          |    Classes: java.lang.String
                          |             java.lang.Object
                          |             [I
                          |             (3 classes)
                          +-- "app", AppLoader
                                Classes: app.Query
                                          app.Quick
                                          (2 classes)
                    """);

    private LiveJvmMonitor.Frame frame() {
        var metrics = new JVMMetrics(1, 4000, 1024, 2048, 10240, 0, 1000, 8, 1, 1, List.of());
        var threads = ManagementFactory.getThreadMXBean();
        var info = threads.getThreadInfo(Thread.currentThread().threadId(), 8);
        var state =
                new LiveJvmMonitor.State(
                        metrics,
                        OptionalDouble.of(42),
                        LocalTime.NOON,
                        null,
                        List.of(new MetricHistory.Sample(42, 1, 1)),
                        List.of(info));
        var classes =
                new ClassDiagnostics.Classes(
                        List.of(new ClassDiagnostics.Trend(4, 0, 1)),
                        "Compiler",
                        4,
                        4,
                        0,
                        1,
                        0,
                        1,
                        index,
                        ui.request().type(),
                        List.of("FIELDS", "METHODS"));
        var machine =
                new JvmDetails.Machine(
                        new JvmDetails.RuntimeDetails("JDK", "25", "vendor", 42, 4000),
                        new JvmDetails.HostDetails("host", "arch", 8, 0, 0, null),
                        List.of(), Map.of("bits", "64"));
        var feed = new FlightFeed.Snapshot(samples, List.of("load"), List.of("compile"), "", 30);
        return new LiveJvmMonitor.Frame(
                state,
                new Diagnostics.Data(
                        100000,
                        ui.request(),
                        List.of(),
                        List.of(),
                        List.of(),
                        Map.of(),
                        Map.of(),
                        info,
                        "No deadlocks",
                        classes,
                        machine,
                        feed,
                        ""));
    }

    private String render(int w, int h) {
        var lines = ui.draw(new DashboardView(), target, frame(), w, h);
        assertEquals(h, lines.size());
        // Panels use the full terminal width. Leave the final cell clear to prevent scrolling.
        for (int i = 0; i < h; i++)
            assertEquals(i == h - 1 ? w - 1 : w, lines.get(i).columnLength());
        return String.join("\n", lines.stream().map(Object::toString).toList());
    }

    private String keys(String keys) {
        for (int k : keys.toCharArray()) {
            assertTrue(ui.key(k, frame()));
            render(128, 36);
        }
        return render(128, 36);
    }

    private static void assertInk(AttributedString row, String text, AttributedStyle ink) {
        int at = row.toString().indexOf(text);
        assertTrue(at >= 0, row::toString);
        assertEquals(
                new AttributedString(text, ink), row.subSequence(at, at + text.length()), text);
    }

    @Test
    void panelBordersAndPaddingPreserveNestedColors() {
        var rows = ui.draw(new DashboardView(), target, frame(), 149, 36);
        assertInk(rows.get(3), "┌", InspectorGrid.EDGE);
        assertInk(rows.get(3), "CPU HISTORY", InspectorGrid.WHITE);
        assertInk(rows.get(0), "LIVE", InspectorGrid.MINT);
        assertInk(rows.get(1), "1 Overview", InspectorGrid.ACTIVE);
        assertInk(rows.get(8), "█", InspectorGrid.MINT);
        assertInk(rows.get(13), "█", InspectorGrid.GOLD);
        assertInk(rows.get(20), "ALLOC/s", InspectorGrid.DIM);
        assertInk(rows.get(21), "▸", InspectorGrid.SELECT);
        assertInk(rows.get(21), "RUNNABLE", InspectorGrid.SELECT.foregroundRgb(0x76e2cb));
        assertInk(rows.get(12), "No deadlocks", InspectorGrid.MINT);
    }

    @Test
    void selectionMovesAcrossTheFullRowInIndexedColor() {
        var indexed = new Explorer(256);
        var selection = InspectorGrid.SELECT.backgroundRgb(0x005f5f).bold();
        keys("5e");
        indexed.key('5', frame());
        indexed.key('e', frame());
        var rows = indexed.draw(new DashboardView(), target, frame(), 149, 36);
        assertInk(rows.get(12), "▸", selection);
        indexed.key(Explorer.DOWN, frame());
        rows = indexed.draw(new DashboardView(), target, frame(), 149, 36);
        assertInk(rows.get(13), "▸", selection);
        assertEquals(new AttributedString(" ", selection), rows.get(13).subSequence(82, 83));
        assertEquals(
                new AttributedString(" ", InspectorGrid.TEXT), rows.get(12).subSequence(82, 83));
    }

    @Test
    void tabsStayWithinBounds() {
        for (int w : new int[] {60, 80, 98, 128, 154})
            for (int h : new int[] {24, 30, 36, 42}) {
                for (int k : "12345678".toCharArray()) {
                    ui.key(k, frame());
                    assertTrue(render(w, h).contains("LIVE"));
                }
                ui.key('f', frame());
                assertTrue(render(w, h).contains("FLAME GRAPH"));
            }
    }

    @Test
    void nestedViewsSurviveResizing() {
        for (String path : List.of("3\r", "5c", "5p", "5j", "5e", "5e\r", "6l", "7\r", "8af")) {
            keys(path);
            for (int height = 24; height <= 42; height++) {
                String screen = render(60 + (height - 24) * 6, height);
                assertTrue(screen.contains("LIVE"));
                if (path.equals("5e")) assertTrue(screen.contains("4 matches"));
            }
        }
    }

    @Test
    void browsingAndSearching() {
        assertEquals(4, index.classes().size());
        assertEquals(2L, index.packages().get("app"));
        assertTrue(keys("5p").contains("PACKAGE MIX"));
        assertTrue(keys("e/Query").contains("1 matches"));
        assertTrue(keys("\r").contains("TYPE DETAILS"));
        assertEquals("app.Query", ui.request().type().name());
        assertTrue(keys("b").contains("CLASS BROWSER"));
        assertTrue(keys("j").contains("JIT COMPILER"));
        assertTrue(keys("c").contains("LOADER HIERARCHY"));
        assertTrue(keys("l").contains("Metaspace"));
    }

    @Test
    void sampleWindowsAndGraphWeights() {
        var profile = new Profile(samples, 100, true);
        assertEquals(1024, profile.total());
        assertEquals(1024, profile.find(bytes.path()).self());
        assertEquals(0, profile.find(List.of("App.start")).self());
        assertEquals(1024, profile.timeline()[27]);
        assertEquals(0, new Profile(samples, 128, true).total());
        assertEquals(1, new Profile(samples, 128, false).total());
        assertEquals(0, new Profile(samples, 130, false).total());
    }

    @Test
    void linkedNavigationAndZoom() {
        assertTrue(keys("7\r").contains("ALLOCATION SITES"));
        assertTrue(keys("f").contains("ALLOCATION FLAME GRAPH"));
        ui.key(Explorer.UP, frame());
        assertTrue(keys("\r").contains("App.start"));
        assertTrue(keys("rm").contains("CPU FLAME GRAPH"));
        assertTrue(keys("bc").contains("CPU HOTSPOTS"));
        assertTrue(keys("1\r").contains("STACK TRACE"));
        assertTrue(keys("b ").contains("PAUSED"));
        assertTrue(keys(" ").contains("LIVE"));
    }

    @Test
    void inspectLocalClassWithoutLoadingTarget() {
        var rows =
                ClassIndex.inspect(new ClassIndex.Entry("java.lang.String", "bootstrap"), ".", ".");
        assertTrue(rows.stream().anyMatch(s -> s.startsWith("substring(")));
        assertEquals(24, ObjectLayoutEstimate.align(20, 8));
        assertEquals("a b c", TabView.clean("a\033b\nc"));
    }

    @Test
    void loaderMetadataUsesTheLoaderDataPointer() {
        var snapshot =
                ClassIndex.parse(
                        """
                        +-- <bootstrap>
                              | Loader Data: 0xabcdef
                              | Classes: java.lang.Object
                              +-- "app", AppLoader
                                     Loader Data: 0x222
                                     Classes: test.App
                        """,
                        """
                        0xabc  0xdef  0x222     1      8192    1500 AppLoader
                        0x000  0x000  0xabcdef  1      8192    5500 <boot class loader>
                        """);
        assertEquals(5500, snapshot.loaders().getFirst().metadata());
        assertEquals(1500, snapshot.loaders().getLast().metadata());
        assertEquals(1, snapshot.loaders().getLast().depth());
    }

    @Test
    void classFilterAcceptsQuitAndTabKeysAsText() {
        assertTrue(keys("5/q1").contains("0 matches"));
        assertTrue(ui.filtering());
        assertTrue(keys("\033").contains("4 matches"));
        assertFalse(ui.filtering());
        assertTrue(keys("b").contains("CLASS LOADING"));
    }

    @Test
    void flameGraphCombinesCommonCallersAndKeepsSelfCost() {
        var other = new FlightFeed.Sample(99, "", 1, List.of("App.start", "Other.work"), "main");
        var caller = new FlightFeed.Sample(99, "", 1, List.of("App.start"), "main");
        var tree = new Profile(List.of(cpu, cpu, other, caller, bytes), 100, false);
        var start = tree.find(List.of("App.start"));
        assertEquals(4, start.value());
        assertEquals(1, start.self());
        assertEquals(2, tree.find(cpu.path()).value());
        assertEquals(start, tree.find(List.of("App.start", "Expired.method")));
        assertEquals("App.run", Profile.ranked(tree.methods()).getFirst());
    }

    private void panel(String[] rows, int x, int y, int w, int h, String title) {
        int top = y + 2, bottom = top + h - 1, left = x - 1, right = left + w - 1;
        assertTrue(rows[top].startsWith("┌─ " + title, left), () -> rows[top]);
        assertEquals('┐', rows[top].charAt(right));
        assertEquals('└', rows[bottom].charAt(left));
        assertEquals('┘', rows[bottom].charAt(right));
        for (int i = top + 1; i < bottom; i++) {
            assertEquals('│', rows[i].charAt(left));
            assertEquals('│', rows[i].charAt(right));
        }
    }

    private String[] preview(String input) {
        keys(input);
        var rows = render(149, 36).split("\n");
        assertTrue(rows[0].startsWith("JVM INSPECTOR   PID 42"));
        assertTrue(
                rows[1].startsWith(
                        " 1 Overview    2 Memory    3 Threads    4 GC    5 Classes    6 JVM    7"
                                + " Objects    8 Profiling"));
        assertTrue(rows[35].contains("Space Pause"));
        return rows;
    }

    @Test
    void previewPanelCoordinates() {
        var rows = preview("1");
        panel(rows, 1, 1, 96, 7, "CPU HISTORY");
        panel(rows, 99, 1, 51, 7, "GARBAGE COLLECTION");
        panel(rows, 1, 9, 96, 7, "HEAP MEMORY");
        panel(rows, 99, 9, 51, 7, "PLATFORM THREADS");
        panel(rows, 1, 17, 149, 14, "THREAD DETAILS");
        assertEquals(79, rows[20].indexOf("STATE"));
        assertEquals(117, rows[20].indexOf("ALLOC/s"));
        rows = preview("2");
        panel(rows, 1, 1, 96, 10, "HEAP POOLS");
        panel(rows, 99, 1, 51, 10, "NON-HEAP");
        panel(rows, 1, 12, 96, 10, "HEAP HISTORY");
        panel(rows, 99, 12, 51, 10, "BUFFER POOLS");
        panel(rows, 1, 23, 149, 8, "LAST COLLECTION");
        rows = preview("3");
        panel(rows, 1, 1, 149, 30, "PLATFORM THREADS");
        rows = preview("\r");
        panel(rows, 1, 1, 149, 15, "PLATFORM THREADS");
        panel(rows, 1, 17, 52, 14, "SELECTED THREAD");
        panel(rows, 55, 17, 95, 14, "STACK TRACE");
        rows = preview("4");
        panel(rows, 1, 1, 149, 8, "COLLECTION DURATION");
        panel(rows, 1, 10, 94, 8, "HEAP HISTORY");
        panel(rows, 97, 10, 53, 8, "GARBAGE COLLECTION");
        panel(rows, 1, 19, 94, 12, "GC EVENTS");
        panel(rows, 97, 19, 53, 12, "SELECTED GC");
        rows = preview("5");
        panel(rows, 1, 3, 94, 14, "CLASS LOADING");
        panel(rows, 97, 3, 53, 14, "ACTIVITY");
        panel(rows, 1, 18, 94, 13, "RECENT EVENTS");
        panel(rows, 97, 18, 53, 13, "CLASS LOADERS");
        rows = preview("e");
        panel(rows, 1, 3, 149, 3, "SEARCH");
        panel(rows, 1, 7, 85, 23, "CLASS BROWSER");
        panel(rows, 88, 7, 62, 23, "EVENTS");
        rows = preview("\r");
        panel(rows, 1, 3, 149, 5, "CLASS INSPECTOR");
        panel(rows, 1, 9, 85, 21, "MEMBERS");
        panel(rows, 88, 9, 62, 21, "TYPE DETAILS");
        rows = preview("6");
        panel(rows, 1, 1, 50, 10, "JAVA RUNTIME");
        panel(rows, 53, 1, 47, 10, "HOST");
        panel(rows, 102, 1, 48, 10, "MEMORY SETTINGS");
        panel(rows, 1, 12, 83, 19, "HOTSPOT FLAGS");
        panel(rows, 86, 12, 64, 19, "OBJECT LAYOUT");
        rows = preview("7");
        panel(rows, 1, 1, 94, 8, "ALLOCATION RATE");
        panel(rows, 97, 1, 53, 8, "ALLOCATION SUMMARY");
        panel(rows, 1, 10, 94, 12, "ALLOCATIONS BY TYPE");
        panel(rows, 97, 10, 53, 21, "ALLOCATION STACK");
        panel(rows, 1, 23, 94, 8, "SOURCES");
        rows = preview("8");
        panel(rows, 1, 3, 96, 20, "CPU HOTSPOTS");
        panel(rows, 99, 3, 51, 20, "SELECTED STACK");
        panel(rows, 1, 24, 96, 7, "TOP CALL PATHS");
        panel(rows, 99, 24, 51, 7, "SAMPLE SHARE");
        rows = preview("f");
        panel(rows, 1, 3, 149, 22, "CPU FLAME GRAPH");
        panel(rows, 1, 26, 149, 5, "FRAME DETAILS");
    }

    @Test
    void publishedStateDoesNotChangeWhenInputHistoryChanges() {
        var source = new ArrayList<MetricHistory.Sample>();
        source.add(new MetricHistory.Sample(12.5, 1, 3));
        var metrics = new JVMMetrics(1, 1, 1048576, 2097152, 4194304, 0, 0, 8, 3, 3, List.of());
        var state = new LiveJvmMonitor.State(
                metrics, OptionalDouble.of(12.5), LocalTime.NOON, null, source, List.of());
        source.clear();
        assertEquals(1, state.history().size());
        assertThrows(UnsupportedOperationException.class, () -> state.history().clear());
    }
}
