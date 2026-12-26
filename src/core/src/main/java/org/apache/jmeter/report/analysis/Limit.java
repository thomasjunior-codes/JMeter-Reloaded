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
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.apache.jmeter.report.config.ConfigurationException;

/**
 * A pass/fail limit, such as {@code p95<800} for the whole run or {@code Login:errors<=1} for a transaction.
 *
 * @param transaction name or regular expression of the transactions; null for the whole run
 * @param metric what is limited
 * @param percentile index of the percentile for {@link Metric#PERCENTILE}
 * @param label name of the metric in the report
 * @param operator one of {@code < <= > >=}
 * @param value the limit
 */
record Limit(String transaction, Metric metric, int percentile, String label, String operator, double value) {
    private static final Pattern SYNTAX = Pattern.compile(
            "(?:(.*):)?\\s*([A-Za-z]+(?:[0-9.]+)?)\\s*(<=|>=|<|>|=)\\s*([0-9]*\\.?[0-9]+)\\s*(ms|s|%|/s)?"); // $NON-NLS-1$

    /** Outcome of a limit for the whole run or for a transaction. */
    record Result(String transaction, String metric, String limit, String actual, boolean passed) {
    }

    /**
     * Reads limits separated by semicolons.
     *
     * @param text value of the property
     * @param percentiles the percentiles of the statistics table
     * @return the limits
     * @throws ConfigurationException when a limit is not understood: a typo must not let a run pass
     */
    static List<Limit> parse(String text, List<Double> percentiles) throws ConfigurationException {
        List<Limit> limits = new ArrayList<>();
        for (String part : text.split(";")) { // $NON-NLS-1$
            if (!part.isBlank()) {
                limits.add(parseOne(part.trim(), percentiles));
            }
        }
        return limits;
    }

    private static Limit parseOne(String text, List<Double> percentiles) throws ConfigurationException {
        Matcher matcher = SYNTAX.matcher(text);
        if (!matcher.matches()) {
            throw error(text, "write limits like p95<800, errors<=1 or Login:avg<300"); // $NON-NLS-1$
        }
        String name = matcher.group(2);
        Metric metric = Metric.byName(name);
        int percentile = -1;
        String label = metric == null ? null : metric.title();
        if (metric == null && name.toLowerCase(Locale.ROOT).matches("p[0-9.]+")) { // $NON-NLS-1$
            metric = Metric.PERCENTILE;
            percentile = indexOf(percentiles, name.substring(1));
            if (percentile < 0) {
                throw error(text, "the report has the percentiles " + percentiles // $NON-NLS-1$
                        + ", set aggregate_rpt_pct1, aggregate_rpt_pct2 or aggregate_rpt_pct3 for others"); // $NON-NLS-1$
            }
            label = percentileTitle(percentiles.get(percentile));
        }
        if (metric == null) {
            throw error(text, "\"" + name + "\" is not one of avg, median, min, max, p90, p95, p99, errors, throughput, apdex and samples");
        }
        String unit = matcher.group(5);
        boolean fits = unit == null || switch (metric.unit()) {
            case MS -> "ms".equals(unit) || "s".equals(unit); // $NON-NLS-1$ // $NON-NLS-2$
            case PERCENT -> "%".equals(unit); // $NON-NLS-1$
            case RATE -> "/s".equals(unit); // $NON-NLS-1$
            case NUMBER -> false;
        };
        if (!fits) {
            throw error(text, "the unit " + unit + " does not fit"); // $NON-NLS-1$ // $NON-NLS-2$
        }
        double value = Double.parseDouble(matcher.group(4)) * ("s".equals(unit) ? 1000 : 1); // $NON-NLS-1$
        String operator = matcher.group(3);
        if ("=".equals(operator)) { // $NON-NLS-1$
            // for shells that take < and > for themselves
            operator = metric.lowerIsBetter() ? "<=" : ">="; // $NON-NLS-1$ // $NON-NLS-2$
        }
        String transaction = matcher.group(1) == null ? null : matcher.group(1).trim();
        return new Limit(transaction, metric, percentile, label, operator, value);
    }

    private static int indexOf(List<Double> percentiles, String text) {
        try {
            return percentiles.indexOf(Double.valueOf(text));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static ConfigurationException error(String limit, String reason) {
        return new ConfigurationException("Invalid limit \"" + limit + "\" in " + AnalysisConfiguration.LIMITS + ": " + reason);
    }

    static String percentileTitle(double percentile) {
        return Metric.number(percentile, 3) + "th pct"; // $NON-NLS-1$
    }

    /** Checks the limit; one result for the whole run, or one for each transaction that matches. */
    List<Result> check(RunData run) {
        List<RunData.Stat> stats = new ArrayList<>();
        if (transaction != null) {
            run.transactions().stream().filter(stat -> matches(stat.name())).forEach(stats::add);
        } else if (run.total() != null) {
            stats.add(run.total());
        }
        if (stats.isEmpty()) {
            // nothing was measured: the limit cannot be said to hold
            return List.of(new Result(transaction, label, text(), "No samples", false)); // $NON-NLS-1$
        }
        return stats.stream().map(stat -> {
            double actual = actual(stat);
            return new Result(transaction == null ? null : stat.name(), label, text(), Metric.format(actual, metric.unit()), holds(actual));
        }).toList();
    }

    private boolean matches(String name) {
        if (transaction.equals(name)) {
            return true;
        }
        try {
            return Pattern.matches(transaction, name);
        } catch (PatternSyntaxException e) {
            return false; // a plain name with characters such as "("
        }
    }

    private double actual(RunData.Stat stat) {
        return switch (metric) {
            case AVERAGE -> stat.average();
            case MEDIAN -> stat.median();
            case MINIMUM -> stat.minimum();
            case MAXIMUM -> stat.maximum();
            case PERCENTILE -> stat.percentiles().get(percentile);
            case ERRORS -> stat.errors();
            case THROUGHPUT -> stat.throughput();
            case APDEX -> stat.apdex();
            case SAMPLES -> (double) stat.samples();
        };
    }

    /** Whether a value keeps the limit. An unknown value does not. */
    boolean holds(double actual) {
        return switch (operator) {
            case "<" -> actual < value; // $NON-NLS-1$
            case "<=" -> actual <= value; // $NON-NLS-1$
            case ">" -> actual > value; // $NON-NLS-1$
            default -> actual >= value;
        };
    }

    /** The limit as text, such as "≤ 800 ms". */
    String text() {
        String sign = switch (operator) {
            case "<=" -> "≤"; // $NON-NLS-1$ // $NON-NLS-2$
            case ">=" -> "≥"; // $NON-NLS-1$ // $NON-NLS-2$
            default -> operator;
        };
        return sign + " " + Metric.format(value, metric.unit()); // $NON-NLS-1$
    }

    /** Whether this limit on the whole run says how much load is too much. */
    boolean judgesLoad() {
        return transaction == null && (metric == Metric.AVERAGE || metric == Metric.MEDIAN || metric == Metric.PERCENTILE || metric == Metric.ERRORS);
    }

    /** Value of the metric in a part of the run, for limits that {@link #judgesLoad()}. */
    double actual(Timeline.Slice slice, List<Double> percentiles) {
        return switch (metric) {
            case AVERAGE -> slice.average();
            case MEDIAN -> slice.percentile(50);
            case PERCENTILE -> slice.percentile(percentiles.get(percentile));
            case ERRORS -> slice.errorPercent();
            default -> throw new IllegalStateException(metric.name());
        };
    }
}
