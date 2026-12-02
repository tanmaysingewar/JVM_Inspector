# JVM Inspector

A local Java process inspector with a compact black-and-white terminal dashboard.
Requires a JDK 25 or newer, Maven, and a terminal of at least 60 columns by 24 rows.
For the full graph layout, use roughly 100–140 columns and 30–40 rows.

## Build and open

```sh
mvn package
./bin/jvminspector
```

Or launch the executable JAR:

```sh
java -jar target/jvm-inspector-1.0-SNAPSHOT.jar
```

The opening screen lists discoverable JVMs with their process IDs. Use **↑ / ↓**
to select an application, then **Enter** to start monitoring it. The list refreshes
every two seconds and the dashboard samples every second.

| Key | Action |
| --- | --- |
| ↑ / ↓ (or k / j) | Select a JVM |
| Enter | Open the selected JVM's dashboard |
| r | Refresh the process list |
| b / Esc | Return from the dashboard to the process list |
| q / Ctrl+C | Quit and restore the terminal |

## Install the global command

After building, run this once from the project directory:

```sh
./bin/install-jvminspector
jvminspector
```

The installer links the launcher into `~/.local/bin`; no sudo is needed. It
refuses to overwrite an unrelated existing command. If that directory is not
on your PATH, add this line to `~/.zshrc` and open a new terminal:

```sh
export PATH="$HOME/.local/bin:$PATH"
```

You can now run `jvminspector` from any directory. Rebuild with `mvn package`
after source changes; the global command uses the updated JAR in this checkout.
Keep the checkout in place. If you move it, remove the old link and rerun the
installer from its new location. To uninstall:

```sh
rm "$HOME/.local/bin/jvminspector"
```

## Reading the dashboard

- **Layout:** a large CPU history graph sits above side-by-side heap and thread
  panels, with garbage collection totals underneath. White text and gray borders
  use the terminal's default background, preserving its transparency; the process
  picker uses a light selection bar.
- **History graphs:** real samples accumulate once per second, with the newest
  sample on the right. Up to 180 samples are retained per selected JVM. Narrow
  graphs show the most recent samples that fit. CPU, heap (MiB), and thread graphs
  scale independently; their scale is labeled. Missing CPU readings leave gaps.
- **CPU:** the application's share of all available processors. One fully busy
  thread on eight processors is approximately 12.5%. The first sample shows
  “Measuring…” because CPU usage requires two samples.
- **Heap memory:** used versus maximum Java heap, with a usage bar. Committed
  memory is the heap already allocated by the JVM. Non-heap is shown separately.
  The usage bar is always a share of the maximum heap; the history graph shows
  used MiB with its own scale. Compact memory labels such as `256M` mean MiB.
- **Threads:** live and peak platform thread counts, excluding virtual threads.
- **Garbage collection:** cumulative collection counts and milliseconds since
  the target JVM started, not changes during the latest refresh.

An unavailable measurement is shown as unavailable or N/A. If a process stops
or rejects attachment, the dashboard explains what happened; press **b** to
choose another process. Small terminal windows show a resize prompt.

### Smaller text

Font size is controlled by your terminal application, not by JVM Inspector. Use
your terminal's font-size setting to reduce the text size; this also makes room
for more graph columns and rows. The dashboard adapts when you resize the window.

## Plain CLI commands

These commands are also suitable for redirected output and scripts:

```sh
jvminspector list
jvminspector list --include-self
jvminspector monitor --pid 12345 --interval 2s
jvminspector --help
```

The interactive screen requires a real terminal. With redirected input/output,
a no-argument launch prints guidance instead. Monitoring uses local JVM attach
and JMX: the target must allow attachment and the current user must have access.

## Verification

```sh
mvn test
```

Tests cover metric meaning, unknown values, process selection, connection errors,
terminal bounds, graph scaling and missing samples, bounded immutable history,
and terminal control character sanitization.
