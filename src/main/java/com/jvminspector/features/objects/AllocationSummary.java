package com.jvminspector.features.objects;

import com.jvminspector.features.jfr.FlightFeed;
import com.jvminspector.features.profiling.Profile;

import java.util.Arrays;
import java.util.List;

/** Allocation totals, ranked types, and per-second rates for the current JFR window. */
public record AllocationSummary(Profile profile, double rateDivisor, List<String> rankedTypes) {
    public static AllocationSummary from(FlightFeed.Snapshot feed, long nowSeconds) {
        var profile = new Profile(feed.samples(), nowSeconds, true);
        return new AllocationSummary(profile, feed.seconds() * 1048576.0,
                Profile.ranked(profile.types()));
    }

    public double averageMiBPerSecond(long bytes) {
        return bytes / rateDivisor;
    }

    public List<Double> ratesMiBPerSecond() {
        return Arrays.stream(profile.timeline()).map(bytes -> bytes / 1048576).boxed().toList();
    }
}
