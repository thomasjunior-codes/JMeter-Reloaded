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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import org.apache.jmeter.junit.JMeterTestCase;
import org.apache.jmeter.samplers.SampleResult;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;

class LiveModelTest extends JMeterTestCase {

    private static SampleResult sample(String label, long start, long elapsed, boolean ok, String code) {
        SampleResult r = SampleResult.createTestSample(start, start + elapsed);
        r.setSampleLabel(label);
        r.setSuccessful(ok);
        r.setResponseCode(code);
        r.setResponseMessage(ok ? "OK" : "Server Error");
        r.setThreadName("Buyers 1-" + (start % 3 + 1));
        r.setGroupThreads(3);
        r.setAllThreads(5);
        r.setBytes(1024L);
        return r;
    }

    @Test
    void histogramPercentilesAreClose() {
        Histogram h = new Histogram();
        for (int i = 1; i <= 10_000; i++) {
            h.add(i);
        }
        assertEquals(1, h.min());
        assertEquals(10_000, h.max());
        assertEquals(5_000, h.percentile(50), 5_000 / Histogram.SUB_BUCKETS);
        assertEquals(9_500, h.percentile(95), 9_500 / Histogram.SUB_BUCKETS);
        assertEquals(42, histogramOf(42).percentile(99), 0, "small values are exact");
    }

    private static Histogram histogramOf(long... values) {
        Histogram h = new Histogram();
        for (long v : values) {
            h.add(v);
        }
        return h;
    }

    @Test
    void bucketIndexesGrowWithValues() {
        int previous = -1;
        for (long v = 0; v < 5_000_000; v = v * 3 / 2 + 1) {
            int index = Histogram.index(v);
            assertTrue(index >= previous, "index of " + v);
            assertTrue(Histogram.middle(index) <= v * 1.04 + 1 && Histogram.middle(index) >= v * 0.96 - 1,
                    "middle of the bucket of " + v + " is " + Histogram.middle(index));
            previous = index;
        }
    }

    @Test
    void errorTypesFollowTheReport() {
        SampleResult serverError = sample("a", 0, 10, false, "500");
        assertEquals("500/Server Error", LiveModel.errorType(serverError));
        SampleResult assertion = sample("a", 0, 10, false, "200");
        assertEquals("Assertion failed", LiveModel.errorType(assertion));
        assertEquals("Buyers", LiveModel.threadGroup("Buyers 1-3"));
    }

    @Test
    void jsonHasTheShapeOfTheReportData() {
        LiveModel model = new LiveModel();
        long t0 = 1_700_000_000_000L;
        for (int i = 0; i < 600; i++) {
            model.offer(sample(i % 2 == 0 ? "GET /home" : "POST /login", t0 + i * 100L, 50 + i % 7, i % 50 != 0,
                    i % 50 != 0 ? "200" : "503"));
        }
        assertTrue(model.drain());
        assertFalse(model.drain(), "queue is empty after a drain");

        String json = model.toJson(new LiveModel.Run("Live", true, t0, "plan.jmx"));
        List<String> names = fieldNames(json);
        for (String expected : new String[] {"statistics", "apdex", "errors", "topErrors", "graphs",
                "responseTimesOverTime", "transactionsPerSecond", "totalTPS", "activeThreadsOverTime",
                "responseTimePercentilesOverTime", "responseTimePercentiles", "responseTimeDistribution",
                "syntheticResponseTimeDistribution", "timeVsThreads", "codesPerSecond", "hitsPerSecond",
                "bytesThroughputOverTime", "responseTimeVsRequest", "live"}) {
            assertTrue(names.contains(expected), () -> expected + " in " + json);
        }
        assertTrue(json.contains("\"GET /home-success\""), json);
        assertTrue(json.contains("\"503/Server Error\""), json);
        assertTrue(json.contains("[\"Total\",600,12,2.0,"), json);
    }

    @Test
    void longRunsKeepFewBuckets() {
        LiveModel model = new LiveModel();
        long t0 = 1_700_000_000_000L;
        for (int i = 0; i < 2_000; i++) {
            model.offer(sample("GET /home", t0 + i * 1000L, 20, true, "200"));
        }
        model.drain();
        String json = model.toJson(new LiveModel.Run("Live", false, t0, null));
        int points = json.split("\\],\\[", -1).length;
        assertTrue(json.contains("\"granularity\":16000"), "buckets doubled four times: " + json.substring(0, 400));
        assertTrue(points < 20 * LiveModel.MAX_BUCKETS, "points: " + points);
    }

    @Test
    void clearForgetsEverything() {
        LiveModel model = new LiveModel();
        model.offer(sample("a", 1_000, 10, true, "200"));
        model.drain();
        model.clear();
        String json = model.toJson(new LiveModel.Run("Live", false, 0, null));
        assertFalse(json.contains("statistics"), json);
    }

    private static List<String> fieldNames(String json) {
        List<String> names = new ArrayList<>();
        try (JsonParser p = new JsonFactory().createParser(json)) {
            JsonToken t;
            while ((t = p.nextToken()) != null) {
                if (t == JsonToken.FIELD_NAME) {
                    names.add(p.currentName());
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return names;
    }
}
