# JVM Inspector

JVM Inspector lets you monitor running Java applications from your terminal.
Pick a local JVM to see live CPU and heap usage, garbage collection activity,
and thread states in a single dashboard.

## Screenshots

### JVM picker

![JVM Inspector listing local Java processes and their process IDs](docs/screenshots/jvm-picker.png)

### Live dashboard

![JVM Inspector monitoring CPU history, heap memory, garbage collection, and thread states](docs/screenshots/live-dashboard.png)

## Requirements

- JDK 25 or newer
- A terminal at least 60 columns wide and 24 rows tall. For the full dashboard
  layout, aim for 100–140 columns and 30–40 rows.
- Maven if you're building from source

## Download and install

Download a prebuilt archive from [GitHub Releases](https://github.com/tanmaysingewar/jvm-inspector/releases).
The first release is an early preview tested on macOS. Linux and Windows remain
unverified.

Extract the ZIP or tar.gz, open the extracted directory, and run:

```sh
sh install.sh
export PATH="$HOME/.local/bin:$PATH"
jvminspector
```

The release installer copies files to `~/.local/share/jvminspector` and adds the
command to `~/.local/bin`. Its included README covers uninstalling and upgrading.
A standalone JAR is also available: `java -jar jvminspector-0.1.0.jar`.

## Build and open

```sh
mvn package
./bin/jvminspector
```

Or launch the executable JAR:

```sh
java -jar target/jvm-inspector-0.1.0.jar
```

The opening screen lists discoverable JVMs with their process IDs. Use **↑ / ↓**
to select an application, then **Enter** to start monitoring it. The list refreshes
every two seconds and the dashboard samples every second.

| Key | Action |
| --- | --- |
| ↑ / ↓ (or k / j) | Select a JVM |
| Enter | Open the selected JVM's dashboard |
| r | Refresh the process list |
| ↑ / ↓ (or k / j) on dashboard | Scroll thread details |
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

- **Layout:** garbage collection lifetime totals occupy the right 20% of the top
  row beside CPU history. Heap usage/history and a thread state matrix sit side by side in the middle,
  with a thread details table underneath. Use ↑/↓ or j/k to scroll its live platform thread snapshots.
  White text and gray borders
  use the terminal's default background, preserving its transparency; the process
  picker uses a light selection bar.
- **History graphs:** real samples accumulate once per second, with the newest
  sample on the right. Up to 180 samples are retained per selected JVM. Narrow
  graphs show the most recent samples that fit. The CPU graph scales automatically;
  its scale is labeled. Heap history shows MiB over time. Missing CPU readings leave gaps.
- **Thread matrix:** one grayscale square per sampled platform thread, grouped by
  state. The legend maps each shade to Runnable, Blocked, Waiting, or Timed waiting.
  Counts and the legend sit on the left, with a compact six-row grid on the right.
  Enlarge the terminal if a +N more notice appears.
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

## Local-only connections and offline use

JVM Inspector monitors JVMs on this machine. Connections to the standard JDK
local management agent use IPv4 loopback (`127.0.0.1`), so Wi-Fi and internet
are not required. A target JVM can cache its Wi-Fi address inside an RMI stub;
JVM Inspector keeps the advertised port but routes the connection to loopback.
You do not need to add `java.rmi.server.hostname` to each monitored application.

This still uses local TCP sockets inside your computer. Maven may need internet
to download dependencies and plugins when building; the packaged tool runs
offline. After updating the source, run `mvn package` and restart `jvminspector`.

## Verification

```sh
mvn test
```

Tests cover metric meaning, unknown values, process selection, connection errors,
terminal bounds, graph scaling and missing samples, bounded immutable history,
and terminal control character sanitization.
Connection tests also cover loopback routing, reconnecting to a target whose RMI
stub advertises an unassigned IP address, and refusing a conflicting RMI factory.

## Build release downloads

```sh
./bin/package-release
```

Requires Python 3 and Maven in addition to JDK 25+. This runs the tests and builds
`target/releases/0.1.0/` containing a standalone JAR, ZIP, tar.gz, and
`SHA256SUMS.txt`. Upload those four files to the matching GitHub Release.
The archives contain their own installer and need no source checkout.

## License

MIT, copyright 2026 Tanmay Singewar. See [LICENSE](LICENSE). Bundled dependencies
retain their own licenses; copies and notices are included in the runnable JAR.
