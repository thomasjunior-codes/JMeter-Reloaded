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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class TimelineTest {
    @Test
    void percentilesAreCloseToTheExactOnes() {
        Histogram histogram = new Histogram();
        for (int i = 1; i <= 10_000; i++) {
            histogram.add(i);
        }
        assertEquals(5000, histogram.percentile(50), 60);
        assertEquals(9500, histogram.percentile(95), 100);
        assertEquals(10_000, histogram.count(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY));
        assertTrue(Double.isNaN(new Histogram().percentile(50)));
    }

    @Test
    void longRunsKeepAllSamplesInFewSlices() {
        Timeline timeline = new Timeline();
        int samples = 20_000;
        for (int i = 0; i < samples; i++) {
            timeline.add(1_700_000_000_123L + i * 5000L, 100, i % 10 != 0, "Users 1", 5);
        }
        List<Timeline.Slice> slices = timeline.slices(100);
        assertTrue(slices.size() <= 100 && slices.size() > 50, "slices: " + slices.size());
        assertEquals(samples, slices.stream().mapToLong(Timeline.Slice::samples).sum());
        for (Timeline.Slice slice : slices) {
            assertEquals(0.2, slice.throughput(), 0.01);
            assertEquals(5, slice.users());
        }
    }

    @Test
    void partlyFilledEndsKeepTheirThroughput() {
        Timeline timeline = new Timeline();
        for (int i = 0; i < 1035; i++) {
            timeline.add(10_950 + i * 10L, 5, true, "Users 1", 1);
        }
        List<Timeline.Slice> slices = timeline.slices(100);
        assertEquals(1035, slices.stream().mapToLong(Timeline.Slice::samples).sum());
        for (Timeline.Slice slice : slices) {
            assertEquals(100, slice.throughput(), 3);
        }
    }

    @Test
    void usersOfAllGroupsAddUpAndGapsKeepThem() {
        Timeline timeline = new Timeline();
        timeline.add(0, 10, true, "A 1", 3);
        timeline.add(10, 10, true, "B 1", 4);
        timeline.add(9000, 10, true, "A 1", 2);
        List<Timeline.Slice> slices = timeline.slices(100);
        assertEquals(7, slices.get(0).users());
        assertEquals(7, slices.get(4).users());
        assertEquals(0, slices.get(4).samples());
    }
}
