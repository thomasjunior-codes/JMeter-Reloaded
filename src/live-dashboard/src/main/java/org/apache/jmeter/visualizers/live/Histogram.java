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

package org.apache.jmeter.visualizers.live;

/**
 * Counts of non-negative values in log-linear buckets, for percentiles in constant memory.
 * <p>
 * Values below {@value #EXACT} are counted exactly; above, each power of two is split in {@value #SUB_BUCKETS}
 * buckets, so a percentile is off by less than 1/{@value #SUB_BUCKETS} of its value. Not thread-safe.
 */
final class Histogram {
    static final int EXACT = 256;
    static final int SUB_BUCKETS = 32;
    private static final int EXACT_BITS = 8; // 2^8 == EXACT
    private static final int SUB_BITS = 5; // 2^5 == SUB_BUCKETS
    private static final int OCTAVES = 63 - EXACT_BITS;
    private static final int SIZE = EXACT + OCTAVES * SUB_BUCKETS;

    private int[] counts;
    private long total;
    private long min = Long.MAX_VALUE;
    private long max = Long.MIN_VALUE;

    void add(long value) {
        long v = Math.max(0, value);
        if (counts == null) {
            counts = new int[SIZE];
        }
        counts[index(v)]++;
        total++;
        min = Math.min(min, v);
        max = Math.max(max, v);
    }

    void addAll(Histogram other) {
        if (other.total == 0) {
            return;
        }
        if (counts == null) {
            counts = new int[SIZE];
        }
        for (int i = 0; i < SIZE; i++) {
            counts[i] += other.counts[i];
        }
        total += other.total;
        min = Math.min(min, other.min);
        max = Math.max(max, other.max);
    }

    void reset() {
        counts = null;
        total = 0;
        min = Long.MAX_VALUE;
        max = Long.MIN_VALUE;
    }

    long count() {
        return total;
    }

    long min() {
        return total == 0 ? 0 : min;
    }

    long max() {
        return total == 0 ? 0 : max;
    }

    /**
     * Returns the value below which the given share of the values falls.
     *
     * @param percent share in percent, 0 to 100
     * @return the percentile, or 0 when there are no values
     */
    double percentile(double percent) {
        if (total == 0) {
            return 0;
        }
        if (percent <= 0) {
            return min;
        }
        if (percent >= 100) {
            return max;
        }
        long rank = (long) Math.ceil(percent / 100.0 * total);
        long seen = 0;
        for (int i = 0; i < SIZE; i++) {
            seen += counts[i];
            if (seen >= rank) {
                return Math.max((double) min, Math.min((double) max, middle(i)));
            }
        }
        return max;
    }

    static int index(long v) {
        if (v < EXACT) {
            return (int) v;
        }
        int octave = 63 - Long.numberOfLeadingZeros(v); // >= EXACT_BITS
        int sub = (int) ((v >>> (octave - SUB_BITS)) & (SUB_BUCKETS - 1));
        return EXACT + (octave - EXACT_BITS) * SUB_BUCKETS + sub;
    }

    /** Middle of the values counted in a bucket. */
    static double middle(int index) {
        if (index < EXACT) {
            return index;
        }
        int octave = (index - EXACT) / SUB_BUCKETS + EXACT_BITS;
        int sub = (index - EXACT) % SUB_BUCKETS;
        double width = Math.pow(2, octave - SUB_BITS);
        double low = Math.pow(2, octave) + sub * width;
        return Math.floor(low + (width - 1) / 2);
    }
}
