package com.jvminspector.terminal;

import static com.jvminspector.terminal.InspectorGrid.*;
import static com.jvminspector.terminal.tabs.TabView.clean;
import static com.jvminspector.terminal.tabs.TabView.clock;

import com.jvminspector.terminal.Diagnostics.Request;
import com.jvminspector.terminal.tabs.ClassesTab;
import com.jvminspector.terminal.tabs.TabView;
import com.jvminspector.terminal.tabs.GcTab;
import com.jvminspector.terminal.tabs.JvmTab;
import com.jvminspector.terminal.tabs.MemoryTab;
import com.jvminspector.terminal.tabs.ObjectsTab;
import com.jvminspector.terminal.tabs.OverviewTab;
import com.jvminspector.terminal.tabs.ProfilingTab;
import com.jvminspector.terminal.tabs.ThreadsTab;

import com.sun.tools.attach.VirtualMachineDescriptor;

import org.jline.utils.*;

import java.util.List;

final class Explorer {
    private static final String[] TABS = {
        "Overview", "Memory", "Threads", "GC", "Classes", "JVM", "Objects", "Profiling"
    };
    private final int colors;

    Explorer() {
        this(1 << 24);
    }

    Explorer(int colors) {
        this.colors = colors;
    }

    private final OverviewTab overview = new OverviewTab();
    private final ThreadsTab threads = new ThreadsTab();
    private final ClassesTab classes = new ClassesTab();
    private final GcTab gc = new GcTab();
    private final JvmTab jvm = new JvmTab();
    private final ObjectsTab objects = new ObjectsTab();
    private final ProfilingTab profiling = new ProfilingTab();
    private final TabView[] views = {
        overview, new MemoryTab(), threads, gc, classes, jvm, objects, profiling
    };
    private int tab = 1;
    private LiveJvmMonitor.Frame held;

    boolean filtering() {
        return tab == 5 && classes.filtering();
    }

    Request request() {
        return new Request(tab, threads.selectedId(), classes.inspected(), classes.refresh());
    }

    private void go(int next) {
        views[tab - 1].reset();
        if (tab == 1) threads.reset();
        tab = next;
        views[tab - 1].reset();
        held = null;
        if (next == 5) classes.open();
    }

    boolean key(int key, LiveJvmMonitor.Frame current) {
        boolean enter = key == 13 || key == 10;
        if (filtering()) {
            if (classes.filter(key) == ClassesTab.Action.RESUME) held = null;
            return true;
        }
        int k = Character.toLowerCase(key);
        if (k >= '1' && k <= '8') {
            go(k - '0');
            return true;
        }
        if (k == ' ') {
            held = held == null ? current : null;
            return true;
        }
        if (k == 'b' || k == 27) {
            if (views[tab - 1].back()) return true;
            if (tab == 1) return false;
            go(1);
            return true;
        }
        int delta = key == Explorer.UP || k == 'k' ? -1 : key == Explorer.DOWN || k == 'j' ? 1 : 0;
        int horizontal = key == LEFT ? -1 : key == RIGHT ? 1 : 0;
        switch (tab) {
            case 1, 3 -> {
                if (enter && threads.inspectSelected()) {
                    tab = 3;
                    held = null;
                } else threads.move(delta);
            }
            case 4 -> {
                if (!gc.handle(k, enter)) gc.move(delta);
            }
            case 5 -> {
                switch (classes.handle(k, enter)) {
                    case RESUME -> held = null;
                    case IGNORED -> classes.move(delta);
                    case HANDLED -> {}
                }
            }
            case 6 -> {
                if (k == 'l') jvm.toggleHeaders();
                jvm.move(delta);
            }
            case 7 -> {
                if (enter && objects.selectedSite() != null) {
                    profiling.openAllocation(objects.selectedSite());
                    tab = 8;
                } else objects.navigate(delta, horizontal);
            }
            case 8 -> {
                if (!profiling.handle(k, enter, delta, horizontal))
                    profiling.navigate(delta, horizontal);
            }
            default -> views[tab - 1].move(delta);
        }
        return true;
    }

    static final int LEFT = 1001, RIGHT = 1002, UP = 1003, DOWN = 1004;

    List<AttributedString> draw(
            DashboardView view,
            VirtualMachineDescriptor process,
            LiveJvmMonitor.Frame frame,
            int columns,
            int rows) {
        if (held != null
                && frame.state().error() == null
                && held.data() != null
                && held.data().request().tab() == tab) frame = held;
        else held = null;
        var state = frame.state();
        var data = frame.data();
        if (data == null || columns < 60 || rows < 24)
            return view.dashboard(process, state, columns, rows);
        var grid = new InspectorGrid(columns, rows, colors);
        String error = data.error().isEmpty() ? data.feed().status() : data.error();
        String app = DashboardView.applicationName(process.displayName());
        grid.strip(
                0,
                new AttributedStringBuilder()
                        .style(WHITE)
                        .append("JVM INSPECTOR")
                        .style(DIM)
                        .append("   PID " + process.id() + "   /   " + clean(app))
                        .toAttributedString(),
                line("  " + (held != null ? "PAUSED" : "LIVE") + "   " + clock(data.now()), MINT));
        var nav = new AttributedStringBuilder();
        for (int i = 1; i <= 8; i++) {
            String name = TABS[i - 1];
            if (columns < 95) name = name.substring(0, Math.min(3, name.length()));
            if (i > 1 && columns >= 109) nav.style(TEXT).append("  ");
            nav.style(i == tab ? ACTIVE : TEXT).append(" " + i + " " + name + " ");
        }
        grid.strip(1, nav.toAttributedString(), AttributedString.EMPTY);
        if (!error.isEmpty()) grid.strip(2, line(error, GOLD), AttributedString.EMPTY);
        String hint = "";
        if (data.request().tab() != tab && !(tab >= 7 && data.request().tab() >= 7))
            grid.strip(3, line("Collecting " + TABS[tab - 1] + "…", DIM), AttributedString.EMPTY);
        else {
            hint = views[tab - 1].draw(tab, grid, state, data, columns);
            if (tab == 1) hint = threads.draw(tab, grid, state, data, columns);
        }
        String help =
                filtering()
                        ? "Type filter    Enter Inspect    Esc Clear"
                        : "1–8 Views    "
                                + hint
                                + "    Space "
                                + (held == null ? "Pause" : "Resume")
                                + "    b "
                                + (tab == 1 ? "Processes" : "Back")
                                + "    q Quit";
        var footer = new AttributedStringBuilder();
        for (String part : help.split("    ")) {
            if (footer.length() > 0) footer.style(TEXT).append("    ");
            int split = part.indexOf(' ');
            footer.style(MINT)
                    .append(part.substring(0, split + 1))
                    .style(DIM)
                    .append(part.substring(split + 1));
        }
        grid.strip(
                rows - 1,
                footer.toAttributedString(),
                line(tab >= 7 ? "Rolling 30s · JFR" : "1s refresh", DIM));
        return grid.finish();
    }
}
