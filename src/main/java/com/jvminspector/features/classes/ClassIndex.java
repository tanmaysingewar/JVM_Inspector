package com.jvminspector.features.classes;

import java.io.*;
import java.lang.classfile.ClassFile;
import java.lang.module.ModuleFinder;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;

import javax.management.*;

public record ClassIndex(List<Entry> classes, List<Loader> loaders, Map<String, Long> packages) {
    public record Loader(String name, int depth, int count, long metadata) {
        public String label() {
            return "  ".repeat(depth) + count + "  " + name;
        }
    }

    public record Entry(String name, String loader) {
        public String pkg() {
            int dot = name.lastIndexOf('.');
            return dot < 0 ? "(default)" : name.substring(0, dot);
        }
    }

    static ClassIndex read(MBeanServerConnection server) throws Exception {
        String output =
                command(
                        server,
                        "vmClassloaders",
                        "show-classes=true",
                        "fold=false",
                        "verbose=true");
        String stats = "";
        try {
            stats = command(server, "vmClassloaderStats");
        } catch (Exception ignored) {
            // Some targets only expose the class list.
        }
        return parse(output, stats);
    }

    private static String command(MBeanServerConnection server, String name, String... args)
            throws Exception {
        return (String)
                server.invoke(
                        new ObjectName("com.sun.management:type=DiagnosticCommand"),
                        name,
                        new Object[] {args},
                        new String[] {"[Ljava.lang.String;"});
    }

    public static ClassIndex parse(String output) {
        return parse(output, "");
    }

    public static ClassIndex parse(String output, String stats) {
        var sizes = new HashMap<String, Long>();
        for (String row : stats.split("\\R")) {
            var parts = row.trim().split("\\s+", 7);
            if (parts.length == 7 && parts[2].startsWith("0x") && parts[5].matches("[0-9]{1,18}"))
                sizes.put(parts[2], Long.parseLong(parts[5]));
        }
        long metadata = -1;
        var list = new ArrayList<Entry>();
        var loaders = new ArrayList<Loader>();
        Map<String, Long> groups = new TreeMap<>();
        String loader = "?";
        int depth = 0, count = 0;
        boolean reading = false;
        for (String line : output.split("\\R")) {
            int node = line.indexOf("+-- ");
            if (node >= 0) {
                if (!loader.equals("?")) loaders.add(new Loader(loader, depth, count, metadata));
                depth = Math.min(12, node / 6);
                loader = line.substring(node + 4).strip();
                count = 0;
                metadata = -1;
                reading = false;
                continue;
            }
            String text = line.replace("|", "").strip();
            if (text.startsWith("Loader Data:"))
                metadata = sizes.getOrDefault(text.substring(12).strip(), -1L);
            if (text.startsWith("Classes:")) {
                reading = true;
                text = text.substring(8).strip();
            }
            if (!reading || text.isBlank() || text.startsWith("(")) continue;
            if (text.startsWith("[") || text.contains(" ")) continue;
            count++;
            if (list.size() >= 100000) continue;
            var item = new Entry(text, loader);
            list.add(item);
            groups.merge(item.pkg(), 1L, Long::sum);
        }
        loaders.add(new Loader(loader, depth, count, metadata));
        list.sort(Comparator.comparing(Entry::name));
        return new ClassIndex(List.copyOf(list), List.copyOf(loaders), Map.copyOf(groups));
    }

    // Read class files without loading or running any target code.
    public static List<String> inspect(Entry type, String classPath, String cwd) {
        if (!type.name().matches("[\\p{L}\\p{N}_$.]+") || type.name().contains(".."))
            return List.of("Generated class · no class file");
        String resource = type.name().replace('.', '/') + ".class";
        try {
            for (var module : ModuleFinder.ofSystem().findAll()) {
                if (!module.descriptor().packages().contains(type.pkg())) continue;
                try (var reader = module.open()) {
                    var file = reader.open(resource);
                    if (file.isPresent())
                        try (var in = file.get()) {
                            return members(in, "Local JDK · " + module.descriptor().name());
                        }
                }
            }
            for (String element : classPath.split(java.io.File.pathSeparator)) {
                Path root = Path.of(cwd).resolve(element);
                if (Files.isDirectory(root)) {
                    Path file = root.resolve(resource);
                    if (Files.isRegularFile(file))
                        try (var in = Files.newInputStream(file)) {
                            return members(in, "Class path · " + root);
                        }
                } else if (Files.isRegularFile(root) && element.endsWith(".jar")) {
                    try (var jar =
                            new JarFile(
                                    root.toFile(), false, JarFile.OPEN_READ, Runtime.version())) {
                        var entry = jar.getJarEntry(resource);
                        if (entry != null)
                            try (var in = jar.getInputStream(entry)) {
                                return members(in, "Class path · " + root.getFileName());
                            }
                    }
                }
            }
        } catch (Exception ex) {
            return List.of("Class file unavailable · " + ex.getClass().getSimpleName());
        }
        return List.of("No matching local class file");
    }

    private static List<String> members(InputStream in, String source) throws IOException {
        var model = ClassFile.of().parse(in.readNBytes(4 * 1024 * 1024));
        var rows = new ArrayList<String>();
        rows.add(source);
        rows.add("Version " + model.majorVersion() + " · " + model.flags().flags());
        model.superclass()
                .ifPresent(c -> rows.add("Extends " + c.asInternalName().replace('/', '.')));
        for (var i : model.interfaces())
            rows.add("Implements " + i.asInternalName().replace('/', '.'));
        model.findAttribute(java.lang.classfile.Attributes.runtimeVisibleAnnotations())
                .ifPresent(
                        attrs ->
                                attrs.annotations()
                                        .forEach(
                                                a ->
                                                        rows.add(
                                                                "@"
                                                                        + a.classSymbol()
                                                                                .displayName())));
        rows.add("FIELDS  /  " + model.fields().size());
        for (var f : model.fields())
            rows.add(f.fieldTypeSymbol().displayName() + " " + f.fieldName().stringValue());
        rows.add("METHODS  /  " + model.methods().size());
        for (var m : model.methods())
            rows.add(m.methodName().stringValue() + m.methodTypeSymbol().displayDescriptor());
        return List.copyOf(rows);
    }
}
