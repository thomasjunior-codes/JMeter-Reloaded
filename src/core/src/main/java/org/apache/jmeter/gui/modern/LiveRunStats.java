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

package org.apache.jmeter.gui.modern;

import java.util.Arrays;

import org.apache.jmeter.samplers.SampleResult;

/**
 * Collects live statistics of a test started from the GUI, for the run summary of the modern window: totals and
 * per-second throughput and response times over the last minute.
 * <p>
 * One instance collects for the GUI: {@link LiveRunStatsCollector}, which the GUI adds to the tree it runs, feeds it.
 */
final class LiveRunStats {
    /** Number of one second buckets kept for the charts. */
    static final int WINDOW = 60;

    private static final LiveRunStats INSTANCE = new LiveRunStats();

    private final Object lock = new Object();
    private long startMillis;
    private long endMillis;
    private long samples;
    private long errors;
    private long elapsedSum;
    private final long[] bucketSecond = new long[WINDOW];
    private final long[] bucketCount = new long[WINDOW];
    private final long[] bucketElapsed = new long[WINDOW];
    private volatile boolean running;

    private LiveRunStats() {
    }

    /**
     * @return the instance the run summary reads
     */
    static LiveRunStats getInstance() {
        return INSTANCE;
    }

    void sampleOccurred(SampleResult r) {
        int count = Math.max(1, r.getSampleCount());
        long second = System.currentTimeMillis() / 1000;
        int i = (int) (second % WINDOW);
        synchronized (lock) {
            samples += count;
            errors += r.getErrorCount();
            elapsedSum += r.getTime();
            if (bucketSecond[i] != second) {
                bucketSecond[i] = second;
                bucketCount[i] = 0;
                bucketElapsed[i] = 0;
            }
            bucketCount[i] += count;
            bucketElapsed[i] += r.getTime();
        }
    }

    void testStarted() {
        synchronized (lock) {
            startMillis = System.currentTimeMillis();
            endMillis = 0;
            samples = 0;
            errors = 0;
            elapsedSum = 0;
            Arrays.fill(bucketSecond, 0);
            Arrays.fill(bucketCount, 0);
            Arrays.fill(bucketElapsed, 0);
        }
        running = true;
    }

    void testEnded() {
        synchronized (lock) {
            endMillis = System.currentTimeMillis();
        }
        running = false;
    }

    /**
     * @return the current figures; series hold one value per second, oldest first, ending with the last complete
     * second
     */
    Snapshot snapshot() {
        long now = System.currentTimeMillis();
        long lastSecond = (running ? now : endMillis) / 1000 - 1;
        synchronized (lock) {
            double[] throughput = new double[WINDOW];
            double[] response = new double[WINDOW];
            for (int k = 0; k < WINDOW; k++) {
                long second = lastSecond - (WINDOW - 1 - k);
                int i = (int) Math.floorMod(second, (long) WINDOW);
                if (startMillis > 0 && bucketSecond[i] == second && bucketCount[i] > 0) {
                    throughput[k] = bucketCount[i];
                    response[k] = (double) bucketElapsed[i] / bucketCount[i];
                } else {
                    response[k] = Double.NaN;
                }
            }
            long end = running || endMillis == 0 ? now : endMillis;
            long duration = startMillis > 0 ? Math.max(1, end - startMillis) : 0;
            return new Snapshot(running, samples, errors,
                    samples > 0 ? (double) elapsedSum / samples : 0,
                    duration > 0 ? samples * 1000.0 / duration : 0,
                    throughput, response);
        }
    }

    /** Immutable figures of a run. */
    static final class Snapshot {
        final boolean running;
        final long samples;
        final long errors;
        final double averageMillis;
        final double throughput;
        private final double[] throughputSeries;
        private final double[] responseSeries;

        Snapshot(boolean running, long samples, long errors, double averageMillis, double throughput,
                double[] throughputSeries, double[] responseSeries) {
            this.running = running;
            this.samples = samples;
            this.errors = errors;
            this.averageMillis = averageMillis;
            this.throughput = throughput;
            this.throughputSeries = throughputSeries.clone();
            this.responseSeries = responseSeries.clone();
        }

        double errorPercent() {
            return samples > 0 ? errors * 100.0 / samples : 0;
        }

        double[] throughputSeries() {
            return throughputSeries.clone();
        }

        double[] responseSeries() {
            return responseSeries.clone();
        }
    }
}
