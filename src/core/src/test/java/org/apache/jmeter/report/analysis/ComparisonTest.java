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

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

class ComparisonTest {
    private static RunData.Stat stat(String name, long samples, double p95, double errors) {
        return new RunData.Stat(name, samples, errors, p95 / 2, p95 / 2, 1, p95 * 2, List.of(p95, p95, p95), 10, 1);
    }

    private static RunData run(List<Double> percentiles, RunData.Stat... stats) {
        return new RunData("run", 0, 1, percentiles, stats[0], Arrays.asList(stats), List.of());
    }

    @Test
    void judgesEveryTransaction() {
        List<Double> percentiles = List.of(90.0, 95.0, 99.0);
        RunData before = run(percentiles, stat("slower", 100, 200, 0), stat("faster", 100, 200, 0), stat("same", 100, 200, 0),
                stat("noise", 100, 10, 0), stat("errors", 100, 200, 0), stat("few", 5, 200, 0), stat("gone", 100, 200, 0));
        RunData after = run(percentiles, stat("slower", 100, 230, 0), stat("faster", 100, 170, 0), stat("same", 100, 215, 0.5),
                stat("noise", 100, 14, 0), stat("errors", 100, 100, 2), stat("few", 100, 900, 0), stat("new", 100, 200, 0));
        Map<String, String> states = new TreeMap<>();
        Comparison.of(before, after, 10).rows().forEach(row -> states.put(row.name(), row.state().name()));
        assertEquals(new TreeMap<>(Map.of("slower", "SLOWER", "faster", "FASTER", "same", "SAME", "noise", "SAME", "errors", "ERRORS",
                "few", "FEW", "gone", "GONE", "new", "NEW")), states);
    }

    @Test
    void usesTheAverageWhenThePercentilesDiffer() {
        Comparison comparison = Comparison.of(run(List.of(90.0, 95.0, 99.0), stat("a", 100, 200, 0)),
                run(List.of(50.0, 90.0, 95.0), stat("a", 100, 400, 0)), 10);
        assertEquals("Average", comparison.judgedBy());
        assertEquals(List.of(), comparison.percentiles());
        assertEquals(Comparison.State.SLOWER, comparison.total().state());
    }
}
