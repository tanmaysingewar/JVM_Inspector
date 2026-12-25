package com.jvminspector.terminal.tabs;

import com.jvminspector.features.profiling.Profile;
import static com.jvminspector.features.profiling.Profile.ranked;
import static com.jvminspector.features.profiling.Profile.shortName;

import com.jvminspector.features.profiling.Profile.Site;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Shared selection and stack inspection for Objects and Profiling JFR samples. */
public abstract class SampledTab extends TabView {
    protected int source;
    protected Site site;
    protected String group;

    protected record Selection(int first, List<Site> sites) {}

    protected Selection select(
            Profile profile, Map<String, Long> values, List<String> keys, int visibleRows,
            Function<Site, String> groupKey) {
        if (group != null && values.containsKey(group)) index = keys.indexOf(group);
        int first = start(keys.size(), visibleRows);
        group = keys.get(index);
        var sites =
                ranked(profile.sites()).stream()
                        .filter(s -> groupKey.apply(s).equals(group))
                        .toList();
        if (site != null && sites.contains(site)) source = sites.indexOf(site);
        source = Math.floorMod(source, sites.size());
        site = sites.get(source);
        return new Selection(first, sites);
    }

    protected List<String> stack(Profile profile, int stackHeight, int siteCount, boolean objects) {
        long total = profile.total(), weight = profile.weight(site);
        var stack = new ArrayList<String>();
        stack.add("#" + (objects ? group + "   allocated by" : shortName(site.name())));
        stack.add(objects ? shortName(site.name()) : "");
        stack.add(profile.units(weight) + "   " + share(weight, total) + " of total");
        stack.add(
                profile.allocation()
                        ? "Allocated type   " + site.type()
                        : "Thread   " + profile.thread(site));
        stack.add("");
        stack.add("!CALL PATH    " + (source + 1) + "/" + siteCount);
        stack.add("");
        int depth = 0;
        int skip = Math.max(0, site.path().size() - (stackHeight - 7));
        for (String f : site.path().subList(skip, site.path().size()))
            stack.add("  ".repeat(depth++) + shortName(f));
        stack.add("");
        stack.add("#[ Enter ] " + (objects ? "Profile method" : "Focus caller in flame graph"));
        return stack;
    }

    @Override
    public void reset() {
        super.reset();
        source = 0;
        site = null;
        group = null;
    }

    public void navigate(int delta, int horizontal) {
        if (delta != 0) {
            move(delta);
            source = 0;
            site = null;
            group = null;
        }
        if (horizontal != 0) {
            source += horizontal;
            site = null;
        }
    }
}
