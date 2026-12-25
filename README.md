# JVM Inspector

JVM Inspector lets you monitor running Java applications from your terminal.
Pick a local JVM to see live CPU and heap usage, garbage collection activity,
and thread states. Explore classes, JVM settings, sampled allocations, and live flame graphs in eight terminal tabs.

## Demo · The three-second search

Why does a search stall for three seconds when the longest garbage collection
pause lasts just 10 ms? Follow the blocked thread to the lock owner, then see
what changes when the application rebuilds its index outside the lock.

[![Watch JVM Inspector trace a blocked search to the index refresh thread](docs/screenshots/three-second-search.gif)](https://www.tanmay.work/projects/jvm-inspector#demo)

[Watch the demo (1 min 56 sec)](https://www.tanmay.work/projects/jvm-inspector#demo) · [Download MP4 (70 MB)](https://github.com/tanmaysingewar/JVM_Inspector/releases/download/v0.2.0/jvminspector-demo.mp4?v=8) · [English captions](https://github.com/tanmaysingewar/JVM_Inspector/releases/download/v0.2.0/jvminspector-demo.srt?v=8) · [Video credits](docs/demo-credits.md)

## Screenshots

### JVM picker

![JVM Inspector listing local Java processes and their process IDs](docs/screenshots/jvm-picker.png)

### Earlier single-screen dashboard

![JVM Inspector monitoring CPU history, heap memory, garbage collection, and thread states](docs/screenshots/live-dashboard.png)

## Requirements

- JDK 25 or newer
- A terminal at least 60 columns wide and 24 rows tall. For the full dashboard
  layout, aim for 128–160 columns and 36–42 rows. Narrow terminals clip long fields.
- Maven if you're building from source

## Download and install

Download a prebuilt archive from [GitHub Releases](https://github.com/tanmaysingewar/JVM_Inspector/releases).
This release was tested on macOS. Linux and Windows remain unverified.

Extract the ZIP or tar.gz, open the extracted directory, and run:

```sh
sh install.sh
export PATH="$HOME/.local/bin:$PATH"
jvminspector
```

The release installer copies files to `~/.local/share/jvminspector` and adds the
command to `~/.local/bin`. Its included README covers uninstalling and upgrading.
A standalone JAR is also available: `java -jar jvminspector-0.2.0.jar`.

## Build and open

```sh
mvn package
./bin/jvminspector
```

Or launch the executable JAR:

```sh
java -jar target/jvm-inspector-0.2.0.jar
```

The opening screen lists discoverable JVMs with their process IDs. Use **↑ / ↓**
to select an application, then **Enter** to start monitoring it. The list refreshes
every two seconds and the dashboard samples every second.

| Key | Action |
| --- | --- |
| ↑ / ↓ (or k / j) | Select a JVM |
| Enter | Open the selected JVM's dashboard |
| r | Refresh the process list |
| 1–8 | Switch tab |
| ↑ / ↓ | Select a row or scroll a detail view |
| Space | Freeze or resume the displayed snapshot |
| b / Esc | Close details, return to Overview, then return to the picker |
| q / Ctrl+C | Quit and restore the terminal |

## Eight live tabs

| Key | View | Controls and data |
| --- | --- | --- |
| 1 | Overview | CPU and heap history, collection totals, platform thread states and CPU. Press Enter to inspect the selected thread. |
| 2 | Memory | Heap and non-heap pools, direct and mapped buffers, heap history and the last observed GC. Scroll the pool changes with ↑ / ↓. |
| 3 | Threads | Enter shows a thread's stack, lock owner, waits and blocks. Use ↑ / ↓ to scroll the stack. |
| 4 | GC | Select a collection to pin it. Enter toggles pool changes and trigger details. L follows new events. |
| 5 | Classes | L shows loading trends, C loaders, P packages, J compilations, E the class browser. Press / to filter, Enter to inspect, Esc to clear, R to refresh the index. Use the arrow keys here because J opens the compiler view. |
| 6 | JVM | Browse VM flags and their origins. L compares the estimated layout of one million two-int Stock objects under different header assumptions. This calculation leaves the VM configuration unchanged. |
| 7 | Objects | Select a sampled type with ↑ / ↓ and an allocation path with ← / →. Enter opens that method in Profiling. |
| 8 | Profiling | C shows CPU hotspots, A allocation sites and F the flame graph. Select a method and press Enter to focus its caller. In the graph use ↑ / ↓ for depth, ← / → for siblings, Enter to zoom, M to switch metrics and R to reset. |

### What the measurements cover

- The active view refreshes after each sample, normally about once per second.
  Space freezes the display while collection continues. Change tabs to leave a collector.
- Thread CPU uses one core as 100%. Deadlock checks run at most every 15 seconds
  on Overview and Threads. A selected stack is limited to 64 frames.
- GC notifications begin when the Inspector connects. Event details are limited
  to the latest 512 collections. JVM lifetime totals may include earlier events.
- Classes uses a HotSpot loader snapshot of up to 100,000 non-array classes.
  Refresh after loading more classes. Member information comes from the local
  JDK or a matching file on the target class path. Custom loaders, generated
  classes, nested archives and runtime transformations can differ or have no match.
- Classes uses JDK Flight Recorder (JFR) for recent class and compiler events.
  Objects and Profiling share one JFR stream with a rolling 30-second window,
  capped at 12,000 samples with up to 48 Java frames per stack. Leaving those
  tabs closes the corresponding stream. Streaming may use temporary disk space.
  There is no recording export or playback.
- Allocation amounts are weighted estimates of bytes allocated, including
  short-lived objects. They do not measure retained heap. CPU rankings count
  sampled Java stacks. Waiting for samples is normal on an idle JVM.
  Results depend on target support and permissions.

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

## Reading Overview

- **Layout** — CPU history and garbage collection totals appear at the top.
  Heap memory and platform thread counts sit above the thread table.
  Use ↑ / ↓ or j / k to select a thread, then press Enter to inspect it.
- **History graphs** — CPU and heap charts show the latest 60 samples,
  with the newest sample on the right. Their scales adjust automatically.
- **Platform threads** — Compare runnable, waiting, timed waiting and blocked
  counts. On a small terminal, the counts replace the horizontal bars.
- **CPU:** the application's share of all available processors. One fully busy
  thread on eight processors is approximately 12.5%. CPU usage appears after the second sample.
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

## Source layout

- [`cli/`](src/main/java/com/jvminspector/cli) owns the plain-text `list` and `monitor` commands.
- [`terminal/`](src/main/java/com/jvminspector/terminal) owns the process picker, keyboard controls, and rendering. The eight views live in [`terminal/tabs/`](src/main/java/com/jvminspector/terminal/tabs).
- [`monitoring/`](src/main/java/com/jvminspector/monitoring) contains the shared `MonitoringSession`, MXBean snapshots, process CPU calculation, and metric history. [`connection/`](src/main/java/com/jvminspector/connection) handles local Attach and JMX.
- [`features/`](src/main/java/com/jvminspector/features) contains the functional code behind each tab.

| Feature | Where to start |
| --- | --- |
| [Overview](src/main/java/com/jvminspector/features/overview) | `OverviewSummary` combines the core snapshot with CPU and platform thread-state counts. |
| [Memory](src/main/java/com/jvminspector/features/memory) | `MemoryPools` reads JVM memory and buffer pool MXBeans. |
| [Threads](src/main/java/com/jvminspector/features/threads) | `ThreadDiagnostics` calculates per-thread rates, checks deadlocks, and reads thread details. |
| [GC](src/main/java/com/jvminspector/features/gc) | `GcEvents` captures individual collection notifications. Lifetime totals come from `MetricsCollector`. |
| [Classes](src/main/java/com/jvminspector/features/classes) | `ClassDiagnostics` reads class loading and compiler statistics. `ClassIndex` builds the index and looks up class members. |
| [JVM](src/main/java/com/jvminspector/features/jvm) | `JvmDetails` reads runtime, host, and HotSpot flags. `ObjectLayoutEstimate` calculates the example object's size. |
| [Objects](src/main/java/com/jvminspector/features/objects) | `AllocationSummary` ranks sampled allocation types and calculates allocation rates. |
| [Profiling](src/main/java/com/jvminspector/features/profiling) | `Profile` aggregates samples into hotspots and call trees. The [shared JFR stream](src/main/java/com/jvminspector/features/jfr) supplies events to Classes, Objects, and Profiling. |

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
`target/releases/0.2.0/` containing a standalone JAR, ZIP, tar.gz, and
`SHA256SUMS.txt`. Upload those four files to the matching GitHub Release.
The archives contain their own installer and need no source checkout.

## License

MIT, copyright 2026 Tanmay Singewar. See [LICENSE](LICENSE). Bundled dependencies
retain their own licenses; copies and notices are included in the runnable JAR.
