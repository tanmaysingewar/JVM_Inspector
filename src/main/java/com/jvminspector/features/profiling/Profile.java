package com.jvminspector.features.profiling;

import static com.jvminspector.features.jfr.FlightFeed.Sample;

import java.util.*;

/** Aggregate the same rolling sample window by site, type and full calling context. */
public final class Profile {
    public record Site(String type, List<String> path) {
        public String name() {
            return path.getLast();
        }
    }

    public static class Node {
        final String name;
        final Node parent;
        final Map<String, Node> children = new TreeMap<>();
        long value, self;

        Node(String name, Node parent) {
            this.name = name;
            this.parent = parent;
        }

        public String name() {
            return name;
        }

        public Node parent() {
            return parent;
        }

        public Collection<Node> children() {
            return Collections.unmodifiableCollection(children.values());
        }

        public long value() {
            return value;
        }

        public long self() {
            return self;
        }

        public List<String> path() {
            var out = new ArrayList<String>();
            for (Node n = this; n.parent != null; n = n.parent) out.addFirst(n.name);
            return out;
        }
    }

    final Node root = new Node("All threads", null);
    final Map<Site, Long> sites = new LinkedHashMap<>();
    final Map<Site, String> threads = new HashMap<>();
    final Map<String, Long> types = new HashMap<>(), methods = new HashMap<>();
    final double[] timeline = new double[30];
    final boolean allocation;

    public Profile(List<Sample> samples, long now, boolean allocation) {
        this.allocation = allocation;
        for (var s : samples) {
            if (s.type().isEmpty() == allocation || s.second() <= now - 30 || s.second() > now)
                continue;
            var site = new Site(s.type(), s.path());
            timeline[(int) (s.second() - now + 29)] += s.weight();
            sites.merge(site, s.weight(), Long::sum);
            methods.merge(site.name(), s.weight(), Long::sum);
            types.merge(s.type(), s.weight(), Long::sum);
            threads.put(site, s.thread());
            Node node = root;
            node.value += s.weight();
            for (String name : s.path()) {
                var parent = node;
                node = node.children.computeIfAbsent(name, key -> new Node(key, parent));
                node.value += s.weight();
            }
            node.self += s.weight();
        }
    }

    public Node root() {
        return root;
    }

    public Map<Site, Long> sites() {
        return Collections.unmodifiableMap(sites);
    }

    public String thread(Site site) {
        return threads.get(site);
    }

    public boolean allocation() {
        return allocation;
    }

    public long total() {
        return root.value;
    }

    public Map<String, Long> types() {
        return Collections.unmodifiableMap(types);
    }

    public long weight(Site site) {
        return sites.get(site);
    }

    public double[] timeline() {
        return timeline.clone();
    }

    public Map<String, Long> methods() {
        return Collections.unmodifiableMap(methods);
    }

    public Node find(List<String> path) {
        var n = root;
        for (var key : path) {
            var child = n.children.get(key);
            if (child == null) break;
            n = child;
        }
        return n;
    }

    public static <T> List<T> ranked(Map<T, Long> values) {
        return values.keySet().stream()
                .sorted(
                        Comparator.<T>comparingLong(values::get)
                                .reversed()
                                .thenComparing(Object::toString))
                .toList();
    }

    public static String shortName(String method) {
        int end = method.lastIndexOf('.');
        return end < 0 ? method : method.substring(method.lastIndexOf('.', end - 1) + 1);
    }

    public String units(long n) {
        return allocation ? String.format(Locale.ROOT, "%.2f MiB", n / 1048576.0) : n + " samples";
    }
}
