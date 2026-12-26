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

import java.util.Arrays;

/** Counts response times in ranges that are 2% wide, so percentiles of any set of samples cost little memory. */
final class Histogram {
    private static final double LOG_WIDTH = Math.log(1.02);

    private int[] counts = {};
    private long total;

    void add(long millis) {
        int bin = millis <= 0 ? 0 : 1 + (int) (Math.log((double) millis) / LOG_WIDTH);
        ensure(bin + 1);
        counts[bin]++;
        total++;
    }

    void addAll(Histogram other) {
        ensure(other.counts.length);
        for (int i = 0; i < other.counts.length; i++) {
            counts[i] += other.counts[i];
        }
        total += other.total;
    }

    private void ensure(int size) {
        if (size > counts.length) {
            counts = Arrays.copyOf(counts, Math.max(size, Math.min(counts.length * 2, 1024)));
        }
    }

    /** Response time that the given share of the samples does not exceed, or NaN without samples. */
    double percentile(double percent) {
        if (total == 0) {
            return Double.NaN;
        }
        long rank = Math.max(1, (long) Math.ceil(total * percent / 100));
        long seen = 0;
        for (int i = 0; i < counts.length; i++) {
            seen += counts[i];
            if (seen >= rank) {
                return i == 0 ? 0 : Math.rint(Math.exp((i - 0.5) * LOG_WIDTH));
            }
        }
        return Double.NaN;
    }

    /** Number of samples above {@code from} and up to {@code to} milliseconds, by the middle of each range. */
    long count(double from, double to) {
        long sum = 0;
        for (int i = 0; i < counts.length; i++) {
            double middle = i == 0 ? 0 : Math.exp((i - 0.5) * LOG_WIDTH);
            if (counts[i] > 0 && middle > from && middle <= to) {
                sum += counts[i];
            }
        }
        return sum;
    }
}
