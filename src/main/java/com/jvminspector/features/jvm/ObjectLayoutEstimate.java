package com.jvminspector.features.jvm;

import java.util.Map;

/** Estimates a two-int object's size and the array holding one million references to it. */
public record ObjectLayoutEstimate(
        int headerBytes, int alignment, long objectBytes, long referenceArrayBytes) {

    private static final long OBJECT_COUNT = 1_000_000;

    public static ObjectLayoutEstimate stock(Map<String, String> flags, boolean alternateHeaders) {
        boolean x64 = flags.get("bits").equals("64");
        int alignment = Integer.parseInt(flags.getOrDefault("ObjectAlignmentInBytes", "8"));
        boolean compact = Boolean.parseBoolean(flags.get("UseCompactObjectHeaders")) ^ alternateHeaders;
        int header = !x64 || compact
                ? 8
                : Boolean.parseBoolean(flags.get("UseCompressedClassPointers")) ? 12 : 16;
        int reference = !x64 || Boolean.parseBoolean(flags.get("UseCompressedOops")) ? 4 : 8;
        long size = align(header + 8, alignment);
        long array = align(align(header + 4, x64 ? 8 : 4) + OBJECT_COUNT * reference, alignment);
        return new ObjectLayoutEstimate(header, alignment, size, array);
    }

    public long combinedBytes() {
        return OBJECT_COUNT * objectBytes + referenceArrayBytes;
    }

    public static long align(long bytes, int alignment) {
        return ((bytes + alignment - 1) / alignment) * alignment;
    }
}
