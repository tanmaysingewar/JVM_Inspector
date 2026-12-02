package com.jvminspector.cli;

import com.jvminspector.discovery.JVMProcessDiscovery;
import com.jvminspector.terminal.ProcessDescriptionFormatter;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

import java.util.concurrent.Callable;

@Command(
        name = "list",
        description = "List discoverable local JVM processes.",
        mixinStandardHelpOptions = true
)
public class ListCommand implements Callable<Integer> {

    @Spec
    private CommandSpec spec;

    @Option(
            names = "--include-self",
            description = "Include JVM Inspector in the process list."
    )
    private boolean includeSelf;

    @Override
    public Integer call() {
        try {
            return listProcesses();
        } catch (SecurityException exception) {
            spec.commandLine().getErr().println(
                    "ERROR: JVM discovery was denied. Check your process permissions."
            );
            return 5;
        } catch (RuntimeException exception) {
            spec.commandLine().getErr().println(
                    "ERROR: Unable to list JVM processes."
            );
            return 1;
        }
    }

    private int listProcesses() {
        var processes = new JVMProcessDiscovery().discover(includeSelf);
        var formatter = new ProcessDescriptionFormatter();
        var out = spec.commandLine().getOut();

        out.println("JVM INSPECTOR — RUNNING PROCESSES");
        out.println();
        out.printf("%-10s %s%n", "PID", "APPLICATION");
        out.println("----------------------------------------");

        for (var process : processes) {
            String application = formatter.format(process.displayName());
            out.printf("%-10s %s%n", process.id(), application);
        }

        if (processes.isEmpty()) {
            out.println("No JVM processes discovered"
                    + (includeSelf ? "." : " other than this inspector."));
        }

        out.printf("%nTotal: %d JVM processes%n", processes.size());

        return 0;
    }
}