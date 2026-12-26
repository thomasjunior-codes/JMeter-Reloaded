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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** A figure of a run that a limit can be set on. */
enum Metric {
    AVERAGE("Average", Unit.MS, true), // $NON-NLS-1$
    MEDIAN("Median", Unit.MS, true), // $NON-NLS-1$
    MINIMUM("Minimum", Unit.MS, true), // $NON-NLS-1$
    MAXIMUM("Maximum", Unit.MS, true), // $NON-NLS-1$
    /** One of the three percentiles of the statistics table. */
    PERCENTILE("pct", Unit.MS, true), // $NON-NLS-1$
    ERRORS("Errors", Unit.PERCENT, true), // $NON-NLS-1$
    THROUGHPUT("Throughput", Unit.RATE, false), // $NON-NLS-1$
    APDEX("Apdex", Unit.NUMBER, false), // $NON-NLS-1$
    SAMPLES("Samples", Unit.NUMBER, false); // $NON-NLS-1$

    enum Unit { MS, PERCENT, RATE, NUMBER }

    private final String title;
    private final Unit unit;
    private final boolean lowerIsBetter;

    Metric(String title, Unit unit, boolean lowerIsBetter) {
        this.title = title;
        this.unit = unit;
        this.lowerIsBetter = lowerIsBetter;
    }

    String title() {
        return title;
    }

    Unit unit() {
        return unit;
    }

    boolean lowerIsBetter() {
        return lowerIsBetter;
    }

    /** Metric of a limit, or null for a name that is none. */
    static Metric byName(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "avg", "average", "mean" -> AVERAGE;
            case "median", "p50" -> MEDIAN;
            case "min" -> MINIMUM;
            case "max" -> MAXIMUM;
            case "errors", "error" -> ERRORS;
            case "throughput", "tps" -> THROUGHPUT;
            case "apdex" -> APDEX;
            case "samples" -> SAMPLES;
            default -> null;
        };
    }

    /** Text of a value, such as "1.25 s" or "0.8%". */
    static String format(double value, Unit unit) {
        if (Double.isNaN(value)) {
            return "–"; // $NON-NLS-1$
        }
        return switch (unit) {
            case MS -> value >= 1000 ? number(value / 1000, 2) + " s" : number(value, value < 10 ? 1 : 0) + " ms"; // $NON-NLS-1$ // $NON-NLS-2$
            case PERCENT -> number(value, 2) + "%"; // $NON-NLS-1$
            case RATE -> number(value, value < 100 ? 2 : 0) + "/s"; // $NON-NLS-1$
            case NUMBER -> number(value, 3);
        };
    }

    /** A number without needless zeros. */
    static String number(double value, int decimals) {
        BigDecimal rounded = BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros();
        return (rounded.scale() < 0 ? rounded.setScale(0) : rounded).toPlainString();
    }
}
