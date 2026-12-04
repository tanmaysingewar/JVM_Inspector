# JVM Inspector

A live terminal dashboard for Java applications running on your computer.

This is an early preview release, tested on macOS. The included shell launchers
are intended for macOS/Linux; Linux and Windows remain unverified. You need a
**JDK 25 or newer** to run the application. Maven is not required for this download.

## Install the command

Extract the complete ZIP or tar.gz archive, open a terminal in its extracted
`jvminspector-<version>` directory, and run:

```sh
sh install.sh
export PATH="$HOME/.local/bin:$PATH"
jvminspector
```

Add the PATH line to `~/.zshrc` or your shell configuration if needed. The
installer copies release files into `~/.local/share/jvminspector` and creates a
launcher in `~/.local/bin`. You can remove the extracted download afterward.
The installer refuses to overwrite an existing installation.

Alternatively, run without installing:

```sh
java -jar lib/jvminspector.jar
```

Use a terminal at least 60 columns by 24 rows; 100–140 columns and 30–40 rows
provide more space for graphs and thread details.

## Controls

- Arrow keys: select a JVM; Enter: open its dashboard.
- Arrow keys or j/k on the dashboard: scroll thread details.
- b or Esc: return to the JVM list.
- q or Ctrl+C: quit.

```sh
jvminspector list
jvminspector monitor --pid 12345 --interval 2s
jvminspector --help
```

Monitoring uses local loopback sockets; Wi-Fi and internet are not required.
The target JVM must allow attachment and be accessible to your user. This tool
provides no remote JVM monitoring. CPU is normalized across all processors:
one busy thread on eight processors is approximately 12.5%.

## Upgrade or uninstall

Remove the previous installation before installing another release:

```sh
rm "$HOME/.local/bin/jvminspector"
rm -r "$HOME/.local/share/jvminspector"
```

If you previously installed from a source checkout, remove only its launcher
link (`~/.local/bin/jvminspector`) before running this release's installer.

## Source and licenses

Source: https://github.com/tanmaysingewar/jvm-inspector

JVM Inspector is MIT licensed; see LICENSE. The bundled JAR includes dependency
license texts under `META-INF/licenses/` and third-party notices under `META-INF/`.
