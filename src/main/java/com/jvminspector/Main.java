package com.jvminspector;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Spec;
import com.jvminspector.cli.ListCommand;
import com.jvminspector.cli.MonitorCommand;

@Command(
        name = "jvminspect",
        description = "Inspect and diagnose local JVM applications.",
        mixinStandardHelpOptions = true,
        version = "JVM Inspector 1.0-SNAPSHOT",
        subcommands = {ListCommand.class, MonitorCommand.class}
)
public class Main implements Runnable {

    @Spec
    private CommandSpec spec;

    public static void main(String[] args) {
        int exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
    }

    @Override
    public void run() {
        spec.commandLine().usage(spec.commandLine().getOut());
    }
}