package com.jvminspector.terminal;

import com.jvminspector.discovery.JVMProcessDiscovery;
import com.sun.tools.attach.VirtualMachineDescriptor;

import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.Display;
import org.jline.utils.InfoCmp.Capability;
import org.jline.utils.NonBlockingReader;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;

public final class InteractiveInspector {
    private volatile boolean running = true;
    private LiveJvmMonitor monitor;
    private VirtualMachineDescriptor selectedProcess;
    private List<VirtualMachineDescriptor> processes = List.of();
    private int selected;
    private Explorer explorer;
    private String discoveryError;

    public int run() throws IOException {
        try (Terminal terminal = TerminalBuilder.builder().system(true).dumb(false).build()) {
            var original = terminal.enterRawMode();
            terminal.handle(Terminal.Signal.INT, signal -> running = false);
            var restore =
                    new Thread(
                            () -> {
                                terminal.setAttributes(original);
                                terminal.puts(Capability.cursor_normal);
                                terminal.puts(Capability.exit_ca_mode);
                                terminal.flush();
                            },
                            "jvminspect-terminal-restore");
            Runtime.getRuntime().addShutdownHook(restore);
            try {
                terminal.puts(Capability.enter_ca_mode);
                terminal.puts(Capability.cursor_invisible);
                terminal.flush();
                var display = new Display(terminal, true);
                var view = new DashboardView();
                long nextDiscovery = 0;
                int oldWidth = -1, oldHeight = -1;
                boolean dirty = true;
                LiveJvmMonitor.Frame prior = null;
                while (running) {
                    long now = System.nanoTime();
                    if (monitor == null && now >= nextDiscovery) {
                        discover();
                        dirty = true;
                        nextDiscovery = now + 2_000_000_000L;
                    }
                    int width = Math.max(1, terminal.getWidth());
                    int height = Math.max(1, terminal.getHeight());
                    display.resize(height, width);
                    if (width != oldWidth || height != oldHeight) {
                        display.clear();
                        dirty = true;
                        oldWidth = width;
                        oldHeight = height;
                    }
                    var snapshot = monitor == null ? null : monitor.frame();
                    if (dirty || snapshot != prior) {
                        var frame =
                                monitor == null
                                        ? view.picker(
                                                processes, selected, discoveryError, width, height)
                                        : explorer.draw(
                                                view, selectedProcess, snapshot, width, height);
                        display.update(new java.util.ArrayList<>(frame), 0);
                        prior = snapshot;
                        dirty = false;
                    }
                    int key = readKey(terminal.reader(), monitor != null);
                    if (key == NonBlockingReader.READ_EXPIRED) continue;
                    dirty = true;
                    if (key == -1
                            || key == 3
                            || key == 4
                            || ((key == 'q' || key == 'Q')
                                    && (monitor == null || !explorer.filtering()))) {
                        running = false;
                    } else if (monitor != null) {
                        if (explorer.key(key, snapshot)) monitor.request(explorer.request());
                        else {
                            monitor.close();
                            monitor = null;
                            explorer = null;
                            nextDiscovery = 0;
                            display.clear();
                        }
                    } else if (key == 'r' || key == 'R') {
                        nextDiscovery = 0;
                    } else if (key == '\r' || key == '\n') {
                        if (!processes.isEmpty()) {
                            selectedProcess = processes.get(selected);
                            Integer colors = terminal.getNumericCapability(Capability.max_colors);
                            explorer = new Explorer(colors == null ? 8 : colors);
                            monitor = new LiveJvmMonitor(Long.parseLong(selectedProcess.id()));
                            display.clear();
                        }
                    } else if (key == 'k') {
                        selected = Math.max(0, selected - 1);
                    } else if (key == 'j') {
                        selected = Math.min(Math.max(0, processes.size() - 1), selected + 1);
                    }
                }
                return 0;
            } finally {
                if (monitor != null) monitor.close();
                restore.run();
                try {
                    Runtime.getRuntime().removeShutdownHook(restore);
                } catch (IllegalStateException ignored) {
                    // Shutdown has already started; the hook also restores the terminal.
                }
            }
        }
    }

    /** Decode arrows before handling Escape as Back, in both picker and dashboard. */
    static int readKey(NonBlockingReader reader) throws IOException {
        return readKey(reader, false);
    }

    static int readKey(NonBlockingReader reader, boolean tabs) throws IOException {
        int key = reader.read(100);
        if (key != 27) return key;
        int prefix = reader.read(100);
        if (prefix == NonBlockingReader.READ_EXPIRED || prefix == -1) return 27;
        if (prefix == '[' || prefix == 'O') {
            return switch (reader.read(100)) {
                case 'A' -> tabs ? Explorer.UP : 'k';
                case 'C' -> tabs ? Explorer.RIGHT : NonBlockingReader.READ_EXPIRED;
                case 'D' -> tabs ? Explorer.LEFT : NonBlockingReader.READ_EXPIRED;
                case 'B' -> tabs ? Explorer.DOWN : 'j';
                default -> NonBlockingReader.READ_EXPIRED;
            };
        }
        return NonBlockingReader.READ_EXPIRED;
    }

    private void discover() {
        String selectedId = processes.isEmpty() ? null : processes.get(selected).id();
        try {
            processes =
                    new JVMProcessDiscovery()
                            .discover(false).stream()
                                    .sorted(
                                            Comparator.comparingLong(
                                                    process -> Long.parseLong(process.id())))
                                    .toList();
            selected = Math.min(selected, Math.max(0, processes.size() - 1));
            for (int i = 0; i < processes.size(); i++) {
                if (processes.get(i).id().equals(selectedId)) selected = i;
            }
            discoveryError = null;
        } catch (RuntimeException exception) {
            processes = List.of();
            selected = 0;
            discoveryError =
                    "Unable to discover JVMs. Check process permissions and press r to retry.";
        }
    }
}
