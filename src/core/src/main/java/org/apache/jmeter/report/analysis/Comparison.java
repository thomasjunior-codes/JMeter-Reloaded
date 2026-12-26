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
import java.util.Map;
import java.util.TreeMap;

/**
 * Differences between a run and its baseline.
 *
 * @param baseline name of the baseline
 * @param begin start of the baseline run
 * @param judgedBy the response time that decides on faster and slower
 * @param percentiles titles of the percentiles that both runs have
 * @param tolerance changes up to this percentage count as the same
 * @param total change of the whole run; null when one of the runs has no samples
 * @param rows changes per transaction
 * @param points the baseline over time; empty when it is not known
 */
record Comparison(String baseline, long begin, String judgedBy, List<String> percentiles, double tolerance, Row total, List<Row> rows,
        List<RunData.Point> points) {
    /** Changes below this many milliseconds are noise, however large they are in percent. */
    private static final double NOISE_MS = 5;
    /** More failed requests than this, in percentage points, are worse than any response time. */
    private static final double ERROR_POINTS = 1;
    /** Percentiles of fewer samples depend on chance. */
    private static final int MIN_SAMPLES = 20;

    enum State { ERRORS, SLOWER, FASTER, SAME, FEW, NEW, GONE }

    /** Change of a transaction; the figures of a run without it are null. */
    record Row(String name, State state, RunData.Stat before, RunData.Stat after) {
    }

    static Comparison of(RunData before, RunData after, double tolerance) {
        boolean samePercentiles = before.percentiles().equals(after.percentiles());
        Map<String, RunData.Stat[]> pairs = new TreeMap<>();
        before.transactions().forEach(stat -> pairs.computeIfAbsent(stat.name(), key -> new RunData.Stat[2])[0] = stat);
        after.transactions().forEach(stat -> pairs.computeIfAbsent(stat.name(), key -> new RunData.Stat[2])[1] = stat);
        List<Row> rows = new ArrayList<>();
        pairs.forEach((name, pair) -> rows.add(row(name, pair[0], pair[1], samePercentiles, tolerance)));
        Row total = before.total() == null || after.total() == null ? null
                : row(after.total().name(), before.total(), after.total(), samePercentiles, tolerance);
        List<String> titles = samePercentiles ? after.percentiles().stream().map(Limit::percentileTitle).toList() : List.of();
        return new Comparison(before.name(), before.begin(), samePercentiles ? titles.get(1) : Metric.AVERAGE.title(), titles, tolerance,
                total, rows, before.points());
    }

    private static Row row(String name, RunData.Stat before, RunData.Stat after, boolean samePercentiles, double tolerance) {
        return new Row(name, state(before, after, samePercentiles, tolerance), before, after);
    }

    private static State state(RunData.Stat before, RunData.Stat after, boolean samePercentiles, double tolerance) {
        if (before == null) {
            return State.NEW;
        }
        if (after == null) {
            return State.GONE;
        }
        if (Math.min(before.samples(), after.samples()) < MIN_SAMPLES) {
            return State.FEW;
        }
        if (after.errors() - before.errors() > ERROR_POINTS) {
            return State.ERRORS;
        }
        double old = samePercentiles ? before.percentiles().get(1) : before.average();
        double change = (samePercentiles ? after.percentiles().get(1) : after.average()) - old;
        if (Math.abs(change) <= Math.max(NOISE_MS, old * tolerance / 100)) {
            return State.SAME;
        }
        return change > 0 ? State.SLOWER : State.FASTER;
    }
}
