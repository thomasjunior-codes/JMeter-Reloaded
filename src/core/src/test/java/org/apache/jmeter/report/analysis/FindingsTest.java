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
import java.util.function.IntUnaryOperator;

import org.junit.jupiter.api.Test;

class FindingsTest {
    private static final List<Double> PERCENTILES = List.of(90.0, 95.0, 99.0);

    /** A run with one request per user and second. */
    private static Timeline run(int seconds, IntUnaryOperator users, IntUnaryOperator elapsed, IntUnaryOperator failEvery) {
        Timeline timeline = new Timeline();
        for (int second = 0; second < seconds; second++) {
            int count = users.applyAsInt(second);
            int fail = failEvery.applyAsInt(second);
            for (int user = 0; user < count; user++) {
                timeline.add(second * 1000L + user * 1000L / count, elapsed.applyAsInt(second), fail == 0 || user % fail != 0, "Users 1", count);
            }
        }
        return timeline;
    }

    private static Findings.Profile profile(TestType type, Timeline timeline, String limits) throws Exception {
        return Findings.of(type, timeline, Limit.parse(limits, PERCENTILES), PERCENTILES);
    }

    private static void assertFinding(Findings.Profile profile, String level, String title) {
        assertTrue(profile.findings().stream().anyMatch(finding -> finding.level().equals(level) && finding.title().startsWith(title)),
                () -> level + " \"" + title + "\" expected in " + profile.findings());
    }

    @Test
    void breakpointIsWhereResponseTimesClimb() throws Exception {
        Findings.Profile profile = profile(TestType.BREAKPOINT, run(200, t -> 1 + t / 2, t -> t < 120 ? 100 : 900, t -> 0), "");
        assertFinding(profile, Findings.CRITICAL, "Breaking point: between 5");
        assertEquals("users", profile.loadUnit());
        Findings.Level broken = profile.levels().stream().filter(Findings.Level::failing).findFirst().orElseThrow();
        assertTrue(broken.from() <= 61 && broken.to() >= 61, () -> "61 users is where the system got slow: " + broken);
    }

    @Test
    void breakpointIsJudgedByTheLimits() throws Exception {
        Timeline timeline = run(200, t -> 1 + t / 2, t -> 100 + t, t -> 0);
        assertFinding(profile(TestType.BREAKPOINT, timeline, "p95<200"), Findings.CRITICAL, "Breaking point");
        assertFinding(profile(TestType.BREAKPOINT, timeline, "p95<2 s"), Findings.GOOD, "Held up to 100 users");
    }

    @Test
    void stressNeedsGrowingLoad() throws Exception {
        assertFinding(profile(TestType.STRESS, run(100, t -> 10, t -> 100, t -> 0), ""), Findings.WARNING, "The load did not grow");
    }

    @Test
    void spikeMeasuresTheRecovery() throws Exception {
        IntUnaryOperator users = t -> t >= 60 && t < 90 ? 50 : 10;
        assertFinding(profile(TestType.SPIKE, run(200, users, t -> t >= 60 && t < 120 ? 800 : 100, t -> 0), ""),
                Findings.GOOD, "Recovered in 30 s");
        assertFinding(profile(TestType.SPIKE, run(200, users, t -> t >= 60 ? 800 : 100, t -> 0), ""), Findings.CRITICAL, "Did not recover");
        assertFinding(profile(TestType.SPIKE, run(200, users, t -> 100, t -> t >= 60 && t < 90 ? 5 : 0), ""),
                Findings.CRITICAL, "Requests failed in the spike");
        assertFinding(profile(TestType.SPIKE, run(90, users, t -> 100, t -> 0), ""), Findings.WARNING, "The run ends with the spike");
        assertFinding(profile(TestType.SPIKE, run(200, t -> 10, t -> 100, t -> 0), ""), Findings.WARNING, "No spike found");
    }

    @Test
    void soakFindsSlowGrowth() throws Exception {
        assertFinding(profile(TestType.SOAK, run(600, t -> 10, t -> 100 + t / 3, t -> 0), ""), Findings.CRITICAL, "The system got slower");
        assertFinding(profile(TestType.SOAK, run(600, t -> 10, t -> 100, t -> 0), ""), Findings.GOOD, "Response times did not grow");
        assertFinding(profile(TestType.SOAK, run(600, t -> 10, t -> 100, t -> t < 400 ? 0 : 5), ""), Findings.CRITICAL, "Errors grew");
    }

    @Test
    void loadLooksAtTheFullLoadOnly() throws Exception {
        Findings.Profile profile = profile(TestType.LOAD, run(300, t -> Math.min(20, 1 + t / 5), t -> t < 100 ? 500 : 100, t -> 0), "");
        assertFinding(profile, Findings.INFO, "Full load: 20 users");
        assertFinding(profile, Findings.GOOD, "Response times were stable");
    }

    @Test
    void shortRunsHaveNoFindings() throws Exception {
        for (TestType type : TestType.values()) {
            assertFinding(profile(type, run(2, t -> 5, t -> 100, t -> 0), ""), Findings.WARNING, "The run is too short");
            assertFinding(profile(type, new Timeline(), ""), Findings.WARNING, "The run is too short");
            // any other run gives some result, whatever its shape
            assertTrue(!profile(type, run(30, t -> t % 7 == 0 ? 3 : 0, t -> 100, t -> 0), "").findings().isEmpty());
        }
    }
}
