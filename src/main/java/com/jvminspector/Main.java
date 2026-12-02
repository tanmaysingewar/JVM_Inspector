package com.jvminspector;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Spec;
import com.jvminspector.cli.ListCommand;
import com.jvminspector.cli.MonitorCommand;
import com.jvminspector.terminal.InteractiveInspector;
import java.util.concurrent.Callable;

@Command(
        name = "jvminspector",
        description = "Inspect and diagnose local JVM applications.",
        mixinStandardHelpOptions = true,
        version = "JVM Inspector 1.0-SNAPSHOT",
        subcommands = {ListCommand.class, MonitorCommand.class}
)
public class Main implements Callable<Integer> {

    @Spec
    private CommandSpec spec;

    public static void main(String[] args) {
        int exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
    }

    @Override
    public Integer call() {
        if (System.console() == null || "dumb".equals(System.getenv("TERM"))) {
            spec.commandLine().getOut().println(
                    "Open JVM Inspector in a terminal to choose a JVM with arrow keys.\n"
                    + "For plain output, use: jvminspector list or jvminspector monitor --pid <PID>.");
            return 0;
        }
        try {
            return new InteractiveInspector().run();
        } catch (java.io.IOException exception) {
            spec.commandLine().getErr().println(
                    "Unable to open the interactive terminal. Use jvminspector list or monitor --pid <PID>.");
            return 1;
        }
    }
}
