/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to you under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.jmeter.report.analysis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

import org.apache.jmeter.report.analysis.Metric.Unit;
import org.apache.jmeter.report.analysis.Timeline.Slice;

/** Reads from the timeline of a run what matters for its type of test. */
final class Findings {
    static final String GOOD = "good"; // $NON-NLS-1$
    static final String WARNING = "warning"; // $NON-NLS-1$
    static final String CRITICAL = "critical"; // $NON-NLS-1$
    static final String INFO = "info"; // $NON-NLS-1$

    /** Slices to look at: enough for the shape of the load, long enough to hold a useful number of samples. */
    private static final int SLICES = 120;
    private static final int MAX_LEVELS = 12;
    private static final int MIN_LEVEL_SAMPLES = 10;
    private static final double FAILING_PERCENT = 5;
    private static final long HOUR = 3_600_000;

    /** A statement on the run. */
    record Finding(String level, String title, String text) {
    }

    /** A part of the run to mark in the charts. */
    record Area(String name, long from, long to, String level) {
    }

    /** Results at a range of load. */
    record Level(double from, double to, double throughput, Double average, Double p95, double errors, long samples, boolean failing) {
    }

    /**
     * What the report shows for the type of test.
     *
     * @param loadUnit "users", or "rate" when the number of users does not change and the request rate is the load
     */
    record Profile(String type, String title, String question, String loadUnit, List<Finding> findings, List<Area> areas, List<Level> levels) {
    }

    private final TestType type;
    private final List<Limit> limits;
    private final List<Double> percentiles;
    private final List<Slice> slices;
    private final List<Finding> findings = new ArrayList<>();
    private final List<Area> areas = new ArrayList<>();
    private final List<Level> levels = new ArrayList<>();
    private boolean byUsers = true;

    private Findings(TestType type, Timeline timeline, List<Limit> limits, List<Double> percentiles) {
        this.type = type;
        this.limits = limits.stream().filter(Limit::judgesLoad).toList();
        this.percentiles = percentiles;
        this.slices = timeline.slices(SLICES);
    }

    static Profile of(TestType type, Timeline timeline, List<Limit> limits, List<Double> percentiles) {
        Findings result = new Findings(type, timeline, limits, percentiles);
        if (result.slices.size() < 5) {
            result.add(WARNING, "The run is too short", "There is not enough data for the findings of a " // $NON-NLS-1$ // $NON-NLS-2$
                    + type.title().toLowerCase(Locale.ROOT) + "."); // $NON-NLS-1$
        } else {
            switch (type) {
                case LOAD -> result.load();
                case SOAK -> result.soak();
                case SPIKE -> result.spike();
                case STRESS, BREAKPOINT -> result.growingLoad();
            }
        }
        return new Profile(type.name().toLowerCase(Locale.ROOT), type.title(), type.question(), result.byUsers ? "users" : "rate",
                result.findings, result.areas, result.levels);
    }

    // ---- load and soak: the part of the run at full load ----

    private void load() {
        List<Slice> steady = steadyPart();
        Slice all = merge(steady);
        double share = 100.0 * all.length() / merge(slices).length();
        if (share < 50) {
            add(WARNING, "Only " + Metric.number(share, 0) + "% of the run was at full load", // $NON-NLS-1$ // $NON-NLS-2$
                    "The totals of the report include the ramp-up and ramp-down. Hold the full load longer for firm results."); // $NON-NLS-1$
        }
        failures(all, "at full load"); // $NON-NLS-1$
        int half = steady.size() / 2;
        Slice first = merge(steady.subList(0, half));
        Slice second = merge(steady.subList(half, steady.size()));
        if (slower(first, second)) {
            add(WARNING, "Response times did not settle", "The 95th percentile went from " + ms(first) + " in the first half of the full load to "
                    + ms(second) + " in the second."); // $NON-NLS-1$
        } else {
            add(GOOD, "Response times were stable", "The 95th percentile was " + ms(first) + " in the first half of the full load and "
                    + ms(second) + " in the second."); // $NON-NLS-1$
        }
    }

    private void soak() {
        List<Slice> steady = steadyPart();
        int quarter = Math.max(1, steady.size() / 4);
        Slice first = merge(steady.subList(0, quarter));
        Slice last = merge(steady.subList(steady.size() - quarter, steady.size()));
        double hours = (merge(steady).length() - first.length()) / (double) HOUR;
        if (slower(first, last)) {
            double perHour = (last.percentile(95) - first.percentile(95)) / hours;
            add(p95Change(first, last) > 50 ? CRITICAL : WARNING, "The system got slower over time", // $NON-NLS-1$
                    "The 95th percentile rose from " + ms(first) + " in the first quarter to " + ms(last) + " in the last, "
                    + "about " + Metric.format(perHour, Unit.MS) + " per hour. Look for memory leaks and growing queues or tables.");
        } else {
            add(GOOD, "Response times did not grow", "The 95th percentile was " + ms(first) + " in the first quarter and " + ms(last)
                    + " in the last."); // $NON-NLS-1$
        }
        if (last.throughput() < first.throughput() * 0.9) {
            add(WARNING, "Throughput fell over time", "From " + rate(first) + " in the first quarter to " + rate(last) + " in the last.");
        }
        if (last.errorPercent() > first.errorPercent() + 1) {
            add(CRITICAL, "Errors grew over time", "From " + percent(first) + " of the requests in the first quarter to " + percent(last) + " in the last.");
        }
        failures(merge(steady), "at full load"); // $NON-NLS-1$
        if (merge(steady).length() < HOUR) {
            add(INFO, "A short soak test", "The full load lasted " + duration(merge(steady).length()) // $NON-NLS-1$ // $NON-NLS-2$
                    + ". Leaks often take hours to show."); // $NON-NLS-1$
        }
    }

    /** Longest part of the run with at least 90% of the most users; its first and last slice may be cut, so they are left out. */
    private List<Slice> steadyPart() {
        double full = 0.9 * slices.stream().mapToInt(Slice::users).max().orElse(0);
        int from = 0;
        int to = 0;
        int start = 0;
        for (int i = 0; i <= slices.size(); i++) {
            if (i == slices.size() || slices.get(i).users() < full) {
                if (i - start > to - from) {
                    from = start;
                    to = i;
                }
                start = i + 1;
            }
        }
        if (to - from > 5) {
            from++;
            to--;
        }
        List<Slice> steady = slices.subList(from, to);
        Slice all = merge(steady);
        areas.add(new Area("Full load", all.start(), all.end(), INFO)); // $NON-NLS-1$
        add(INFO, "Full load: " + users(all.users()) + " for " + duration(all.length()), // $NON-NLS-1$ // $NON-NLS-2$
                rate(all) + ", average " + Metric.format(all.average(), Unit.MS) + ", 95th percentile " + ms(all) + ", "
                        + percent(all) + " errors."); // $NON-NLS-1$
        return steady;
    }

    // ---- spike ----

    private void spike() {
        ToDoubleFunction<Slice> load = Slice::users;
        double usual = usual(load);
        double peak = max(load);
        if (peak < 1.5 * usual) {
            byUsers = false;
            load = Slice::throughput;
            usual = usual(load);
            peak = max(load);
        }
        if (peak < (byUsers ? 1.5 : 2) * usual) {
            byUsers = true;
            add(WARNING, "No spike found", "The load never rose far above its usual level."); // $NON-NLS-1$ // $NON-NLS-2$
            return;
        }
        double high = usual + (peak - usual) / 2;
        int top = 0;
        while (load.applyAsDouble(slices.get(top)) < peak) {
            top++;
        }
        int from = top;
        while (from > 0 && load.applyAsDouble(slices.get(from - 1)) >= high) {
            from--;
        }
        int to = top + 1;
        while (to < slices.size() && load.applyAsDouble(slices.get(to)) >= high) {
            to++;
        }
        Slice during = merge(slices.subList(from, to));
        areas.add(new Area("Spike", during.start(), during.end(), WARNING)); // $NON-NLS-1$
        add(INFO, "Spike: " + load(usual) + " to " + load(peak) + " for " + duration(during.length()), // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
                rate(during) + " during the spike, 95th percentile " + ms(during) + ", " + percent(during) + " errors.");
        Slice before = merge(slices.subList(0, from));
        if (before.samples() == 0) {
            add(WARNING, "No load before the spike", "Run the usual load first, so the spike and the recovery can be compared with it.");
            return;
        }
        String change = "The 95th percentile went from " + ms(before) + " to " + ms(during) + ", and " + percent(during) + " of the requests failed.";
        if (during.errorPercent() >= FAILING_PERCENT) {
            add(CRITICAL, "Requests failed in the spike", change); // $NON-NLS-1$
        } else if (during.percentile(95) > 2 * before.percentile(95) + 5) {
            add(WARNING, "The system slowed down in the spike", change); // $NON-NLS-1$
        } else {
            add(GOOD, "The system took the spike", change); // $NON-NLS-1$
        }
        recovery(before, during, slices.subList(to, slices.size()));
    }

    private void recovery(Slice before, Slice during, List<Slice> after) {
        double normal = Math.max(before.percentile(95) * 1.2, before.percentile(95) + 20);
        double errors = before.errorPercent() + 1;
        if (after.stream().mapToLong(Slice::samples).sum() == 0) {
            add(WARNING, "The run ends with the spike", "Go on with the usual load after the spike to see the recovery.");
            return;
        }
        int calm = 0;
        for (int i = 0; i < after.size(); i++) {
            Slice slice = after.get(i);
            calm = slice.samples() > 0 && slice.percentile(95) <= normal && slice.errorPercent() <= errors ? calm + 1 : 0;
            if (calm == 3 || calm > 0 && i == after.size() - 1) {
                long start = after.get(i - calm + 1).start();
                long time = start - during.end();
                if (time > 0) {
                    areas.add(new Area("Recovery", during.end(), start, INFO)); // $NON-NLS-1$
                }
                add(GOOD, time > 0 ? "Recovered in " + duration(time) : "Recovered at once", // $NON-NLS-1$ // $NON-NLS-2$
                        "After the spike, the 95th percentile was back below " + Metric.format(normal, Unit.MS) + "."); // $NON-NLS-1$ // $NON-NLS-2$
                return;
            }
        }
        areas.add(new Area("Not recovered", during.end(), after.get(after.size() - 1).end(), CRITICAL)); // $NON-NLS-1$
        add(CRITICAL, "Did not recover", "The 95th percentile was " + ms(merge(after)) + " after the spike and " + ms(before) + " before it, with "
                + percent(merge(after)) + " errors."); // $NON-NLS-1$
    }

    /** Usual load: the median, or a lower level when the spike fills most of the run. */
    private double usual(ToDoubleFunction<Slice> load) {
        double[] sorted = slices.stream().mapToDouble(load).sorted().toArray();
        double median = sorted[sorted.length / 2];
        return median < 0.7 * sorted[sorted.length - 1] ? median : sorted[sorted.length / 5];
    }

    // ---- stress and breakpoint ----

    private void growingLoad() {
        int fewest = slices.stream().filter(slice -> slice.samples() > 0).mapToInt(Slice::users).min().orElse(0);
        byUsers = max(Slice::users) >= 1.5 * fewest;
        ToDoubleFunction<Slice> load = byUsers ? Slice::users : Slice::throughput;
        double most = max(load);
        int end = slices.size();
        while (load.applyAsDouble(slices.get(end - 1)) < 0.9 * most) {
            end--; // the ramp-down says nothing on growing load
        }
        List<Slice> growth = slices.subList(0, end);
        List<Slice> merged = levels(growth, load, most);
        if (levels.size() < 3) {
            add(WARNING, "The load did not grow", "Raise the number of users or the request rate step by step to see where the limits are.");
            return;
        }
        int broken = firstFailing();
        if (broken < 0) {
            add(GOOD, "Held up to " + load(most), "No level of load " + reason() + "."); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
        } else {
            Level level = levels.get(broken);
            String results = "95th percentile " + ms(merged.get(broken)) + ", " + percent(merged.get(broken)) + " errors";
            String title = type == TestType.BREAKPOINT ? "Breaking point: " : "Trouble starts "; // $NON-NLS-1$ // $NON-NLS-2$
            String where = broken == 0 ? "already at the lowest load, up to " + load(level.to())
                    : "between " + load(levels.get(broken - 1).to()) + " and " + load(level.to());
            add(CRITICAL, title + where, "From there on the system " + reason() + ": " + results + ".");
            if (broken > 0) {
                Level held = levels.get(broken - 1);
                add(INFO, "Held up to " + load(held.to()), rate(merged.get(broken - 1)) + ", 95th percentile " + ms(merged.get(broken - 1)) + ", "
                        + percent(merged.get(broken - 1)) + " errors."); // $NON-NLS-1$
            }
            for (Slice slice : growth) {
                if (load.applyAsDouble(slice) >= level.from()) {
                    areas.add(new Area("Over the limit", slice.start(), growth.get(growth.size() - 1).end(), CRITICAL)); // $NON-NLS-1$
                    break;
                }
            }
        }
        if (byUsers) {
            saturation(most);
        }
    }

    private void saturation(double most) {
        double best = levels.stream().mapToDouble(Level::throughput).max().orElse(0);
        Level full = levels.stream().filter(level -> level.throughput() >= 0.95 * best).findFirst().orElseThrow();
        String highest = "The highest throughput was " + Metric.format(best, Unit.RATE); // $NON-NLS-1$
        if (full.to() <= 0.75 * most) {
            add(WARNING, "Throughput stopped growing at " + load(full.to()), highest + ". More users only waited longer: the system is saturated.");
        } else {
            add(GOOD, "Throughput grew with the load", highest + ", at " + load(full.to()) + "."); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
        }
    }

    /** Groups the slices by load into {@link #levels}, and returns the slices of each level as one. */
    private List<Slice> levels(List<Slice> growth, ToDoubleFunction<Slice> load, double most) {
        int count = byUsers ? (int) Math.min(MAX_LEVELS, most) : MAX_LEVELS;
        List<List<Slice>> groups = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            groups.add(new ArrayList<>());
        }
        for (Slice slice : growth) {
            int index = (int) Math.ceil(load.applyAsDouble(slice) * count / most) - 1;
            groups.get(Math.max(0, Math.min(count - 1, index))).add(slice);
        }
        groups.removeIf(group -> merge(group).samples() < MIN_LEVEL_SAMPLES);
        List<Slice> merged = groups.stream().map(Findings::merge).toList();
        double reference = merged.subList(0, (merged.size() + 2) / 3).stream().mapToDouble(slice -> slice.percentile(95)).min().orElse(0);
        for (int i = 0; i < groups.size(); i++) {
            Slice slice = merged.get(i);
            levels.add(new Level(groups.get(i).stream().mapToDouble(load).min().orElse(0), groups.get(i).stream().mapToDouble(load).max().orElse(0),
                    slice.throughput(), slice.average(), slice.percentile(95), slice.errorPercent(), slice.samples(), failing(slice, reference)));
        }
        return merged;
    }

    private boolean failing(Slice slice, double reference) {
        if (limits.isEmpty()) {
            return slice.errorPercent() >= FAILING_PERCENT || slice.percentile(95) > Math.max(2 * reference, reference + 100);
        }
        return limits.stream().anyMatch(limit -> !limit.holds(limit.actual(slice, percentiles)));
    }

    private String reason() {
        if (limits.isEmpty()) {
            return "takes twice as long as at low load, or fails 5% of the requests"; // $NON-NLS-1$
        }
        return "misses the limits (" + String.join(", ", limits.stream().map(limit -> limit.label() + " " + limit.text()).toList()) + ")";
    }

    /** First level that fails together with the next one: a single bad level can be chance. */
    private int firstFailing() {
        for (int i = 0; i < levels.size(); i++) {
            if (levels.get(i).failing() && (i == levels.size() - 1 || levels.get(i + 1).failing())) {
                return i;
            }
        }
        return -1;
    }

    // ---- helpers ----

    private void failures(Slice slice, String when) {
        if (slice.errorPercent() >= 1) {
            add(slice.errorPercent() >= FAILING_PERCENT ? CRITICAL : WARNING, percent(slice) + " of the requests failed " + when, // $NON-NLS-1$
                    "The Errors page lists what went wrong."); // $NON-NLS-1$
        }
    }

    private static boolean slower(Slice before, Slice after) {
        return p95Change(before, after) > 10 && after.percentile(95) - before.percentile(95) > 5;
    }

    private static double p95Change(Slice before, Slice after) {
        return 100 * (after.percentile(95) / before.percentile(95) - 1);
    }

    private static Slice merge(List<Slice> parts) {
        return Timeline.merge(parts);
    }

    private double max(ToDoubleFunction<Slice> load) {
        return slices.stream().mapToDouble(load).max().orElse(0);
    }

    private void add(String level, String title, String text) {
        findings.add(new Finding(level, title, text));
    }

    private String load(double value) {
        return byUsers ? users((int) Math.round(value)) : Metric.format(value, Unit.RATE);
    }

    private static String users(int users) {
        return users + (users == 1 ? " user" : " users"); // $NON-NLS-1$ // $NON-NLS-2$
    }

    private static String ms(Slice slice) {
        return Metric.format(slice.percentile(95), Unit.MS);
    }

    private static String rate(Slice slice) {
        return Metric.format(slice.throughput(), Unit.RATE);
    }

    private static String percent(Slice slice) {
        return Metric.format(slice.errorPercent(), Unit.PERCENT);
    }

    static String duration(long millis) {
        long seconds = Math.round(millis / 1000.0);
        if (seconds >= 3600) {
            return seconds / 3600 + " h " + seconds % 3600 / 60 + " min"; // $NON-NLS-1$ // $NON-NLS-2$
        }
        if (seconds >= 60) {
            return seconds / 60 + " min" + (seconds % 60 == 0 ? "" : " " + seconds % 60 + " s");
        }
        return seconds + " s"; // $NON-NLS-1$
    }
}
