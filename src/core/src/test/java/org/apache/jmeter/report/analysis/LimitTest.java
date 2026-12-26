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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.apache.jmeter.report.config.ConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class LimitTest {
    private static final List<Double> PERCENTILES = List.of(90.0, 95.0, 99.9);

    private static RunData.Stat stat(String name) {
        return new RunData.Stat(name, 100, 1, 200, 150, 10, 900, List.of(300.0, 400.0, 500.0), 25, 0.9);
    }

    private static final RunData RUN = new RunData("run", 0, 1, PERCENTILES, stat("Total"),
            List.of(stat("Login"), stat("GET http://host:8080/a"), stat("Pay (card)")), List.of());

    private static List<Limit> parse(String text) throws ConfigurationException {
        return Limit.parse(text, PERCENTILES);
    }

    @ParameterizedTest
    @CsvSource({
            "p95<=400, true", "p95<400, false", "p99.9 < 0.6 s, true", "avg<199 ms, false", "median<151, true",
            "min>=10, true", "max<900, false", "errors<=1%, true", "errors<1, false", "throughput>25, false",
            "tps>=25/s, true", "apdex>0.89, true", "samples>=100, true",
            // "=" means the good side of the limit, for shells that take < and > for themselves
            "p95=400, true", "p95=399, false", "tps=25, true", "tps=26, false"})
    void checksTheWholeRun(String text, boolean passed) throws Exception {
        List<Limit.Result> results = parse(text).get(0).check(RUN);
        assertEquals(1, results.size());
        assertEquals(passed, results.get(0).passed(), text);
    }

    @Test
    void checksTransactionsByNameOrPattern() throws Exception {
        assertEquals(List.of("Login"), names("Login:avg<300"));
        assertEquals(List.of("GET http://host:8080/a"), names("GET http://host:8080/a:avg<300"));
        assertEquals(List.of("Pay (card)"), names("Pay (card):avg<300"));
        assertEquals(List.of("Login", "Pay (card)"), names("Login|Pay.*:avg<300"));
        assertEquals(3, names(".*:avg<300").size());
    }

    private static List<String> names(String text) throws ConfigurationException {
        return parse(text).get(0).check(RUN).stream().map(Limit.Result::transaction).toList();
    }

    @Test
    void failsWithoutSamples() throws Exception {
        Limit.Result result = parse("Logout:errors<=1").get(0).check(RUN).get(0);
        assertFalse(result.passed(), "a request that never ran must not pass");
        RunData empty = new RunData("run", 0, 0, PERCENTILES, null, List.of(), List.of());
        assertFalse(parse("errors<=1").get(0).check(empty).get(0).passed());
    }

    @Test
    void readsSeveralLimits() throws Exception {
        assertEquals(3, parse("p95<800; errors<=1 ;Login:avg<300;").size());
        assertTrue(parse(" ").isEmpty());
        assertEquals("≤ 1.5 s", parse("avg<=1500").get(0).text());
    }

    @ParameterizedTest
    @ValueSource(strings = {"p96<100", "p95", "p95<", "speed<3", "avg<5%", "errors<1 ms", "p95<abc", "apdex>1 s", "p9.9.9<1"})
    void rejectsMistakes(String text) {
        assertThrows(ConfigurationException.class, () -> parse(text));
    }
}
