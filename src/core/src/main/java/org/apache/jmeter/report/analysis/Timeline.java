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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Load and results of a run over time, in slices of equal length. The slices start at one second and double in length
 * whenever the run gets longer than {@link #MAX_SLICES} of them, so short and long runs both keep a useful resolution.
 */
final class Timeline {
    static final int MAX_SLICES = 1200;

    /** What happened in a part of the run. */
    static final class Slice {
        private final Map<String, Integer> usersByGroup = new HashMap<>();
        private final Histogram times = new Histogram();
        private long start;
        private long length;
        private long samples;
        private long errors;
        private double sum;
        /** Users carried over from the slice before, for a slice without samples. */
        private int idleUsers;

        private void add(long elapsed, boolean success, String group, int users) {
            samples++;
            sum += elapsed;
            if (!success) {
                errors++;
            }
            times.add(elapsed);
            usersByGroup.merge(group, users, Math::max);
        }

        void addAll(Slice other) {
            samples += other.samples;
            errors += other.errors;
            sum += other.sum;
            length += other.length;
            times.addAll(other.times);
            idleUsers = Math.max(idleUsers, other.idleUsers);
            other.usersByGroup.forEach((group, users) -> usersByGroup.merge(group, users, Math::max));
        }

        long start() {
            return start;
        }

        long end() {
            return start + length;
        }

        long length() {
            return length;
        }

        long samples() {
            return samples;
        }

        int users() {
            return Math.max(idleUsers, usersByGroup.values().stream().mapToInt(Integer::intValue).sum());
        }

        double throughput() {
            return length == 0 ? 0 : samples * 1000.0 / length;
        }

        /** Failed share of the samples in percent. */
        double errorPercent() {
            return samples == 0 ? 0 : errors * 100.0 / samples;
        }

        double average() {
            return samples == 0 ? Double.NaN : sum / samples;
        }

        double percentile(double percent) {
            return times.percentile(percent);
        }

        long count(double from, double to) {
            return times.count(from, to);
        }
    }

    private NavigableMap<Long, Slice> slices = new TreeMap<>();
    private long width = 1000;
    /** Time of the first slice, the same place in every run, so the slices of two runs can be compared. */
    private long origin;
    private long first = Long.MAX_VALUE;
    private long last = Long.MIN_VALUE;

    void add(long time, long elapsed, boolean success, String group, int users) {
        if (slices.isEmpty()) {
            origin = time;
        }
        first = Math.min(first, time);
        last = Math.max(last, time);
        slices.computeIfAbsent(Math.floorDiv(time - origin, width), key -> new Slice()).add(elapsed, success, group, users);
        while (slices.lastKey() - slices.firstKey() >= MAX_SLICES) {
            width *= 2;
            slices = merged(slices, 2);
        }
    }

    private static NavigableMap<Long, Slice> merged(Map<Long, Slice> from, long factor) {
        NavigableMap<Long, Slice> result = new TreeMap<>();
        from.forEach((key, slice) -> result.computeIfAbsent(Math.floorDiv(key, factor), k -> new Slice()).addAll(slice));
        return result;
    }

    /** Puts parts of a run that follow each other into one. */
    static Slice merge(List<Slice> parts) {
        Slice result = new Slice();
        parts.forEach(result::addAll);
        if (!parts.isEmpty()) {
            result.start = parts.get(0).start;
        }
        return result;
    }

    /**
     * The run in at most {@code max} slices, the ones without samples included.
     *
     * @param max most slices to return
     * @return slices in the order of time, of equal length except for the first and the last; empty for a run without samples
     */
    List<Slice> slices(int max) {
        List<Slice> result = new ArrayList<>();
        if (slices.isEmpty()) {
            return result;
        }
        long factor = 1;
        while (Math.floorDiv(slices.lastKey(), factor) - Math.floorDiv(slices.firstKey(), factor) >= max) {
            factor++;
        }
        long length = width * factor;
        NavigableMap<Long, Slice> merged = merged(slices, factor);
        int users = 0;
        for (long key = merged.firstKey(); key <= merged.lastKey(); key++) {
            Slice slice = merged.getOrDefault(key, new Slice());
            slice.start = origin + key * length;
            slice.length = length;
            if (slice.samples == 0) {
                slice.idleUsers = users;
            }
            users = slice.users();
            result.add(slice);
        }
        trimEnds(result, length);
        return result;
    }

    /** The run fills its first and last slice only in part: without this, the throughput would seem to drop there. */
    private void trimEnds(List<Slice> result, long length) {
        if (result.size() < 4) {
            return;
        }
        Slice head = result.get(0);
        head.length = head.end() - first;
        head.start = first;
        if (head.length < length / 2) {
            result.set(0, merge(List.of(head, result.remove(1))));
        }
        int end = result.size() - 1;
        Slice tail = result.get(end);
        tail.length = last + 1 - tail.start;
        if (tail.length < length / 2) {
            result.set(end - 1, merge(List.of(result.get(end - 1), result.remove(end))));
        }
    }
}
