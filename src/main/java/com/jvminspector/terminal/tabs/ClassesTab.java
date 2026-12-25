package com.jvminspector.terminal.tabs;

import com.jvminspector.features.classes.ClassDiagnostics.Trend;
import com.jvminspector.features.classes.ClassIndex;

import java.util.*;

public final class ClassesTab extends TabView {
    public enum Action { IGNORED, HANDLED, RESUME }

    private int sub, refresh;
    private String query = "", scope = "";
    private boolean filtering;
    private ClassIndex.Entry inspected, selectedClass;
    private String selectedPackage;

    public boolean filtering() {
        return filtering;
    }

    public ClassIndex.Entry inspected() {
        return inspected;
    }

    public int refresh() {
        return refresh;
    }

    public void open() {
        refresh++;
    }

    @Override
    public void reset() {
        super.reset();
        mode(0);
    }

    @Override
    public boolean back() {
        if (inspected != null) {
            inspected = null;
            scroll = 0;
        } else if (sub != 0) mode(scope.isEmpty() ? 0 : 2);
        else return false;
        return true;
    }

    @Override
    public void move(int delta) {
        if (inspected != null) scroll(delta);
        else super.move(delta);
    }

    private void mode(int next) {
        sub = next;
        index = scroll = count = 0;
        inspected = selectedClass = null;
        scope = query = "";
        filtering = false;
    }

    public Action filter(int key) {
        boolean enter = key == 13 || key == 10;
        if (key == 27) {
            filtering = false;
            query = "";
        } else if (enter) {
            filtering = false;
            inspected = selectedClass;
        } else if (key == 127 || key == 8) {
            if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
        } else if (key >= 32 && key < 127 && query.length() < 100) query += (char) key;
        index = 0;
        return enter ? Action.RESUME : Action.HANDLED;
    }

    public Action handle(int k, boolean enter) {
        int m = "lcpje".indexOf(k);
        if (m >= 0) {
            mode(m);
            return Action.HANDLED;
        }
        if (k == '/') {
            if (sub != 4 || inspected != null) mode(4);
            filtering = true;
            return Action.HANDLED;
        }
        if (k == 'r') {
            refresh++;
            return Action.RESUME;
        }
        if (enter && sub == 2 && selectedPackage != null) {
            mode(4);
            scope = selectedPackage;
            return Action.HANDLED;
        }
        if (enter && sub == 4) {
            inspected = selectedClass;
            return Action.RESUME;
        }
        return Action.IGNORED;
    }

    private static List<String> trend(List<Double> values, int h, int w, String color) {
        double lo = Collections.min(values);
        return chart(
                values.stream().map(v -> v - lo).toList(),
                90,
                w,
                h,
                Math.max(.001, Collections.max(values) - lo),
                color);
    }

    @Override
    protected void render() {
        modes(
                new String[] {"L Loading", "C Class loaders", "P Packages", "J JIT", "E Events"},
                sub,
                "R Refresh index");
        hint = "L C P J E Classes    / Search    R Refresh";
        var c = data.classes();
        if (c == null) return;
        var ix = c.index();
        var feed = data.feed();
        if (inspected != null) {
            hint = "↑ ↓ Scroll";
            var members = inspected.equals(c.inspected()) ? c.members() : List.of("Reading…");
            int split = 0;
            while (split < members.size() && !members.get(split).startsWith("FIELDS  /")) split++;
            grid.panel(
                    1,
                    3,
                    149,
                    5,
                    "CLASS INSPECTOR",
                    List.of(
                            "#" + inspected.name(),
                            "",
                            "Package    "
                                    + inspected.pkg()
                                    + "        Loader    "
                                    + inspected.loader()));
            grid.panel(
                    1,
                    9,
                    85,
                    21,
                    "MEMBERS  /  CLASS FILE",
                    scrolled(members.subList(split, members.size()), grid.inside(9, 21)));
            var details = new ArrayList<>(members.subList(0, split));
            details.add("");
            details.add("!Local file may differ from loaded bytes");
            grid.panel(88, 9, 62, 21, "TYPE DETAILS", details);
            return;
        }
        if (ix == null && sub != 0 && sub != 3) {
            grid.panel(
                    1,
                    3,
                    149,
                    27,
                    "CLASS INDEX",
                    List.of("Class index unavailable on this target · R retry"));
            return;
        }
        int n = grid.inside(3, 27) - 2;
        switch (sub) {
            case 0 -> {
                var t = c.trends();
                int plot = Math.max(1, (grid.inside(3, 14) - 4) / 2);
                var left =
                        new ArrayList<>(
                                List.of(
                                        fmt(
                                                "#%,d loaded now       %,d loaded since startup   /"
                                                        + "   %,d unloaded",
                                                c.live(), c.total(), c.unloaded()),
                                        "",
                                        "!Loaded classes    ·    Last 90 samples"));
                left.addAll(
                        trend(
                                t.stream().map(Trend::live).toList(),
                                plot,
                                grid.span(1, 94) - 6,
                                "#"));
                left.add(fmt("~Metaspace  %.2f MiB", t.getLast().meta()));
                left.addAll(
                        trend(
                                t.stream().map(Trend::meta).toList(),
                                plot,
                                grid.span(1, 94) - 6,
                                "~"));
                var activity =
                        new ArrayList<>(
                                List.of(
                                        "!Loaded             Unloaded          Net",
                                        fmt(
                                                "#%-19s%-18s%+d",
                                                "+" + c.added(),
                                                "−" + c.removed(),
                                                c.added() - c.removed()),
                                        "",
                                        "!Class loads per sample"));
                activity.addAll(
                        trend(
                                t.stream().map(Trend::added).toList(),
                                grid.inside(3, 14) - 6,
                                grid.span(97, 53) - 5,
                                "#"));
                activity.add("Compilation time   " + c.compilerMs() + " ms");
                grid.panel(1, 3, 94, 14, "CLASS LOADING", left);
                grid.panel(97, 3, 53, 14, "ACTIVITY  /  LAST SECOND", activity);
                var events = new ArrayList<>(List.of("!Time         Event       Class", ""));
                events.addAll(
                        feed.loads().stream().limit(Math.max(1, grid.inside(18, 13) - 3)).toList());
                events.add("#[ E ] Browse events and inspect classes");
                grid.panel(1, 18, 94, 13, "RECENT EVENTS", events);
                var loaders =
                        new ArrayList<>(
                                List.of("!Loader                         Classes    Share", ""));
                if (ix != null)
                    for (var l :
                            ix.loaders().stream()
                                    .sorted(
                                            Comparator.comparingInt(ClassIndex.Loader::count)
                                                    .reversed())
                                    .limit(4)
                                    .toList()) {
                        loaders.add(
                                fmt(
                                        "%-30.29s%-10d%s",
                                        l.name(),
                                        l.count(),
                                        share(l.count(), ix.classes().size())));
                        loaders.add(bar(l.count(), ix.classes().size(), grid.span(97, 53) - 6));
                    }
                grid.panel(97, 18, 53, 13, "CLASS LOADERS", loaders);
            }
            case 1 -> {
                var list =
                        new ArrayList<>(
                                List.of(
                                        "!Loader                                           Classes "
                                                + "         Metadata",
                                        ""));
                list.addAll(
                        window(
                                ix.loaders().stream()
                                        .map(
                                                l ->
                                                        fmt(
                                                                "%-47.46s%-17d%s MiB",
                                                                "  ".repeat(l.depth()) + l.name(),
                                                                l.count(),
                                                                mib(l.metadata())))
                                        .toList(),
                                n));
                var examples = new ArrayList<String>();
                if (!ix.loaders().isEmpty()) {
                    var selected = ix.loaders().get(index);
                    examples.add("#" + selected.name());
                    examples.add("");
                    ix.classes().stream()
                            .filter(e -> e.loader().equals(selected.name()))
                            .limit(n)
                            .map(ClassIndex.Entry::name)
                            .forEach(examples::add);
                }
                grid.panel(1, 3, 94, 27, "PARENT DELEGATION  /  LOADER HIERARCHY", list);
                grid.panel(97, 3, 53, 27, "LOADER SAMPLES", examples);
            }
            case 2 -> {
                var keys = ix.packages().entrySet().stream()
                        .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                                .thenComparing(Map.Entry.comparingByKey()))
                        .map(Map.Entry::getKey)
                        .toList();
                int first = start(keys.size(), n);
                selectedPackage = keys.isEmpty() ? null : keys.get(index);
                var list =
                        new ArrayList<>(
                                List.of(
                                        "!  Prefix                      Classes      Share    "
                                                + " Distribution",
                                        ""));
                for (int i = first; i < Math.min(first + n, keys.size()); i++) {
                    String name = keys.get(i);
                    long amount = ix.packages().get(name);
                    list.add(
                            fmt(
                                    "%s%-28.27s%-13d%-10s%s",
                                    i == index ? "> " : "  ",
                                    name,
                                    amount,
                                    share(amount, ix.classes().size()),
                                    bar(amount, ix.classes().size(), 34)));
                }
                grid.panel(1, 3, 94, 27, "PACKAGE DISTRIBUTION", list);
                grid.panel(
                        97,
                        3,
                        53,
                        27,
                        "PACKAGE MIX",
                        List.of(
                                "#" + ix.classes().size() + " indexed classes",
                                "",
                                "!Largest package group",
                                keys.isEmpty() ? "—" : keys.getFirst(),
                                "",
                                keys.size() + " packages",
                                "Selected " + Objects.toString(selectedPackage, "—"),
                                "",
                                "#[ Enter ] Browse package"));
            }
            case 3 -> {
                var jit =
                        new ArrayList<>(
                                List.of(
                                        "#" + c.compiler(),
                                        "",
                                        "!Cumulative compiler time",
                                        c.compilerMs() + " ms",
                                        "",
                                        "!Code cache used"));
                long used = 0, max = 0;
                for (var p : data.pools())
                    if (p.name().startsWith("Code") && p.usage() != null) {
                        used += p.usage().getUsed();
                        max += p.usage().getMax();
                        jit.add(p.name() + "   " + mib(p.usage().getUsed()) + " MiB");
                    }
                jit.add(6, "~" + mib(used) + " / " + mib(max) + " MiB");
                jit.add(7, bar(used, max, grid.span(97, 53) - 6));
                jit.add(8, "");
                var list =
                        new ArrayList<>(
                                List.of(
                                        "!  Time         Method                                    "
                                                + "       Level       Duration",
                                        ""));
                list.addAll(window(feed.compilations(), n));
                grid.panel(1, 3, 94, 27, "RECENT COMPILATIONS", list);
                grid.panel(97, 3, 53, 27, "JIT COMPILER", jit);
            }
            case 4 -> {
                hint = "/ Filter    ↑ ↓ Select    Enter Inspect    R Refresh";
                String q = query.toLowerCase(Locale.ROOT);
                var matches =
                        ix.classes().stream()
                                .filter(
                                        e ->
                                                (scope.isEmpty() || e.pkg().equals(scope))
                                                        && e.name()
                                                                .toLowerCase(Locale.ROOT)
                                                                .contains(q))
                                .toList();
                n = grid.inside(7, 23) - 2;
                int first = start(matches.size(), n);
                selectedClass = matches.isEmpty() ? null : matches.get(index);
                grid.panel(
                        1,
                        3,
                        149,
                        3,
                        "SEARCH  /  " + (scope.isEmpty() ? "ALL PACKAGES" : scope),
                        List.of(
                                "#/  "
                                        + (query.isEmpty() && !filtering
                                                ? "Type a class or package name"
                                                : query)
                                        + (filtering ? "█" : "")
                                        + "     "
                                        + matches.size()
                                        + " matches"));
                var rows =
                        new ArrayList<>(
                                List.of(
                                        "!  Class                                            "
                                                + " Loader",
                                        ""));
                for (int i = first; i < Math.min(first + n, matches.size()); i++)
                    rows.add(
                            fmt(
                                    "%s%-50.49s%s",
                                    index == i ? "> " : "  ",
                                    matches.get(i).name(),
                                    matches.get(i).loader()));
                grid.panel(1, 7, 85, 23, "CLASS BROWSER", rows);
                grid.panel(
                        88,
                        7,
                        62,
                        23,
                        "EVENTS",
                        feed.loads().stream()
                                .filter(s -> s.toLowerCase(Locale.ROOT).contains(q))
                                .toList());
            }
        }
    }

}
