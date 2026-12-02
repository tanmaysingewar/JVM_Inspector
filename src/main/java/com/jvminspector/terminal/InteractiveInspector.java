package com.jvminspector.terminal;

import com.jvminspector.discovery.JVMProcessDiscovery;
import com.sun.tools.attach.VirtualMachineDescriptor;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.AttributedString;
import org.jline.utils.Display;
import org.jline.utils.InfoCmp.Capability;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;

public final class InteractiveInspector {
    private volatile boolean running = true;
    private LiveJvmMonitor monitor;
    private VirtualMachineDescriptor selectedProcess;
    private List<VirtualMachineDescriptor> processes = List.of();
    private int selected;
    private String discoveryError;

    public int run() throws IOException {
        try (Terminal terminal = TerminalBuilder.builder().system(true).dumb(false).build()) {
            var original = terminal.enterRawMode();
            terminal.handle(Terminal.Signal.INT, signal -> running = false);
            var restore = new Thread(() -> {
                terminal.setAttributes(original);
                terminal.puts(Capability.cursor_normal);
                terminal.puts(Capability.exit_ca_mode);
                terminal.flush();
            }, "jvminspect-terminal-restore");
            Runtime.getRuntime().addShutdownHook(restore);
            try {
                terminal.puts(Capability.enter_ca_mode);
                terminal.puts(Capability.cursor_invisible);
                terminal.flush();
                var display = new Display(terminal, true);
                var view = new DashboardView();
                long nextDiscovery = 0;
                int oldWidth = -1, oldHeight = -1;
                while (running) {
                    long now = System.nanoTime();
                    if (monitor == null && now >= nextDiscovery) {
                        discover();
                        nextDiscovery = now + 2_000_000_000L;
                    }
                    int width = Math.max(1, terminal.getWidth());
                    int height = Math.max(1, terminal.getHeight());
                    display.resize(height, width);
                    if (width != oldWidth || height != oldHeight) {
                        display.clear();
                        oldWidth = width;
                        oldHeight = height;
                    }
                    List<AttributedString> frame = monitor == null
                            ? view.picker(processes, selected, discoveryError, width, height)
                            : view.dashboard(selectedProcess, monitor.state(), width, height);
                    display.update(frame, 0);
                    int key = terminal.reader().read(100);
                    if (key == -1 || key == 3 || key == 4 || key == 'q' || key == 'Q') {
                        running = false;
                    } else if (monitor != null) {
                        if (key == 'b' || key == 'B' || key == 27) {
                            monitor.close();
                            monitor = null;
                            nextDiscovery = 0;
                            display.clear();
                        }
                    } else if (key == 'r' || key == 'R') {
                        nextDiscovery = 0;
                    } else if (key == '\r' || key == '\n') {
                        if (!processes.isEmpty()) {
                            selectedProcess = processes.get(selected);
                            monitor = new LiveJvmMonitor(Long.parseLong(selectedProcess.id()));
                            display.clear();
                        }
                    } else if (key == 27) {
                        // Both normal and application cursor modes (ESC [ A / ESC O A).
                        int prefix = terminal.reader().read(100);
                        if (prefix == '[' || prefix == 'O') {
                            int direction = terminal.reader().read(100);
                            if (direction == 'A') selected = Math.max(0, selected - 1);
                            if (direction == 'B') selected = Math.min(Math.max(0, processes.size() - 1), selected + 1);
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

    private void discover() {
        String selectedId = processes.isEmpty() ? null : processes.get(selected).id();
        try {
            processes = new JVMProcessDiscovery().discover(false).stream()
                    .sorted(Comparator.comparingLong(process -> Long.parseLong(process.id())))
                    .toList();
            selected = Math.min(selected, Math.max(0, processes.size() - 1));
            for (int i = 0; i < processes.size(); i++) {
                if (processes.get(i).id().equals(selectedId)) selected = i;
            }
            discoveryError = null;
        } catch (RuntimeException exception) {
            processes = List.of();
            selected = 0;
            discoveryError = "Unable to discover JVMs. Check process permissions and press r to retry.";
        }
    }
}
