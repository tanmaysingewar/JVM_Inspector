package com.jvminspector.terminal.tabs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Shared thread list and details for Overview and Threads. */
public final class ThreadsTab extends TabView {
    private long thread, selectedThread;

    public long selectedId() {
        return thread;
    }

    public boolean inspectSelected() {
        if (selectedThread <= 0) return false;
        thread = selectedThread;
        return true;
    }

    @Override
    public void reset() {
        super.reset();
        thread = selectedThread = 0;
    }

    @Override
    public boolean back() {
        if (thread == 0) return false;
        thread = 0;
        scroll = 0;
        return true;
    }

    @Override
    public void move(int delta) {
        if (thread != 0) scroll(delta);
        else super.move(delta);
    }

    @Override
    protected void render() {
        hint = "j k Select thread    Enter Inspect";
        var threads = state.threadDetails();
        int y = tab == 1 ? 17 : 1, h = tab == 1 ? 14 : thread == 0 ? 30 : 15;
        int n = grid.inside(y, h) - 1;
        if (n > 11) n--;
        if (thread > 0)
            for (int i = 0; i < threads.size(); i++)
                if (threads.get(i).getThreadId() == thread) index = i;
        int first = start(threads.size(), n);
        boolean wide = width >= 108;
        int span = width - (wide ? 81 : 38);
        String format =
                "%s%-7.7s%-" + span + "." + span + "s" + (wide ? "%-24s%-14s%-17s%s" : "%-15s%s");
        var body = new ArrayList<String>();
        body.add("!" + fmt(format, "  ", "ID", "NAME", "STATE", "CPU %", "ALLOC/s", "BLOCKED"));
        selectedThread = 0;
        for (int i = first; i < Math.min(first + n, threads.size()); i++) {
            var t = threads.get(i);
            long id = t.getThreadId();
            if (i == index) selectedThread = id;
            body.add(
                    fmt(
                            format,
                            i == index ? "> " : "  ",
                            id,
                            t.getThreadName(),
                            t.getThreadState(),
                            data.cpu().containsKey(id) ? fmt("%.1f", data.cpu().get(id)) : "—",
                            data.allocations().containsKey(id)
                                    ? fmt("%.1f KiB", data.allocations().get(id) / 1024)
                                    : "—",
                            t.getBlockedCount()));
        }
        body.add(
                "!  Showing "
                        + (threads.isEmpty() ? 0 : first + 1)
                        + "–"
                        + Math.min(first + n, threads.size())
                        + " of "
                        + threads.size()
                        + " platform threads   ·   Virtual threads excluded");
        grid.panel(1, y, 149, h, tab == 1 ? "THREAD DETAILS" : "PLATFORM THREADS", body);
        if (thread == 0) return;
        hint = "↑ ↓ Scroll stack";
        var t = data.detail();
        boolean ready = t != null && t.getThreadId() == thread;
        grid.panel(
                1,
                17,
                52,
                14,
                "SELECTED THREAD",
                ready
                        ? List.of(
                                "#" + t.getThreadName(),
                                "",
                                "Thread ID       " + thread,
                                "Blocked count   " + t.getBlockedCount(),
                                "Lock owner      " + Objects.toString(t.getLockOwnerName(), "None"),
                                "Lock            " + Objects.toString(t.getLockName(), "None"),
                                "Waited count    " + t.getWaitedCount(),
                                "#" + data.deadlocks(),
                                "",
                                "[ b ] Close details")
                        : List.of("Waiting for thread #" + thread + " · may have exited"));
        var stack = new ArrayList<String>(List.of("!Most recent frame first", ""));
        if (ready)
            stack.addAll(
                    scrolled(
                            Arrays.stream(t.getStackTrace()).map(Object::toString).toList(),
                            Math.max(1, grid.inside(17, 14) - 2)));
        grid.panel(55, 17, 95, 14, "STACK TRACE", stack);
    }

}
