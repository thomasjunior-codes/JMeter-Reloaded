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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.jmeter.report.dashboard.ReportGenerator;
import org.apache.jmeter.report.processor.AbstractSummaryConsumer;
import org.apache.jmeter.report.processor.ListResultData;
import org.apache.jmeter.report.processor.MapResultData;
import org.apache.jmeter.report.processor.ResultData;
import org.apache.jmeter.report.processor.SampleContext;
import org.apache.jmeter.report.processor.ValueResultData;
import org.apache.jmeter.util.JMeterUtils;

/**
 * Figures of a run that limits and comparisons work on. Reports save it as {@code content/js/run-data.json}, so a later
 * run can be compared with them.
 *
 * @param name name of the results file
 * @param begin start of the first sample, in milliseconds since the epoch
 * @param end end of the last sample
 * @param percentiles the three percentiles of the statistics table, such as 90, 95 and 99
 * @param total figures of all samples; null for a run without samples
 * @param transactions figures per transaction
 * @param points the run over time
 */
record RunData(String name, long begin, long end, List<Double> percentiles, Stat total, List<Stat> transactions, List<Point> points) {
    /** Slices of a run that a report draws. */
    static final int POINTS = 100;

    /** Figures of a transaction, or of the whole run. Times are in milliseconds. */
    record Stat(String name, long samples, double errors, double average, double median, double minimum, double maximum,
            List<Double> percentiles, double throughput, double apdex) {
    }

    /** A slice of the run. Times are in milliseconds, or null without samples. */
    record Point(long time, int users, double throughput, double errors, Double average, Double median, Double p95) {
        static Point of(Timeline.Slice slice) {
            boolean empty = slice.samples() == 0;
            return new Point(slice.start(), slice.users(), slice.throughput(), slice.errorPercent(),
                    empty ? null : slice.average(), empty ? null : slice.percentile(50), empty ? null : slice.percentile(95));
        }
    }

    static List<Double> configuredPercentiles() {
        return List.of(
                Double.valueOf(JMeterUtils.getPropDefault("aggregate_rpt_pct1", "90")), // $NON-NLS-1$ // $NON-NLS-2$
                Double.valueOf(JMeterUtils.getPropDefault("aggregate_rpt_pct2", "95")), // $NON-NLS-1$ // $NON-NLS-2$
                Double.valueOf(JMeterUtils.getPropDefault("aggregate_rpt_pct3", "99"))); // $NON-NLS-1$ // $NON-NLS-2$
    }

    /** Collects the figures that the consumers of the report left in the context. */
    static RunData of(String name, SampleContext context) {
        Map<String, Double> apdexes = new HashMap<>();
        double totalApdex = Double.NaN;
        if (context.getData().get(ReportGenerator.APDEX_SUMMARY_CONSUMER_NAME) instanceof MapResultData apdex) {
            for (ResultData item : (ListResultData) apdex.getResult(AbstractSummaryConsumer.RESULT_VALUE_ITEMS)) {
                ListResultData values = values(item);
                apdexes.put(String.valueOf(value(values, 3)), number(values, 0));
            }
            ResultData overall = apdex.getResult(AbstractSummaryConsumer.RESULT_VALUE_OVERALL);
            totalApdex = overall == null ? Double.NaN : number(values(overall), 0);
        }
        Stat total = null;
        List<Stat> transactions = new ArrayList<>();
        if (context.getData().get(ReportGenerator.STATISTICS_SUMMARY_CONSUMER_NAME) instanceof MapResultData statistics) {
            for (ResultData item : (ListResultData) statistics.getResult(AbstractSummaryConsumer.RESULT_VALUE_ITEMS)) {
                ListResultData values = values(item);
                transactions.add(stat(values, apdexes.getOrDefault(String.valueOf(value(values, 0)), Double.NaN)));
            }
            ResultData overall = statistics.getResult(AbstractSummaryConsumer.RESULT_VALUE_OVERALL);
            total = overall == null ? null : stat(values(overall), totalApdex);
        }
        List<Point> points = context.getData().get(TimelineConsumer.NAME) instanceof Timeline timeline
                ? timeline.slices(POINTS).stream().map(Point::of).toList() : List.of();
        return new RunData(name, time(context, ReportGenerator.BEGIN_DATE_CONSUMER_NAME),
                time(context, ReportGenerator.END_DATE_CONSUMER_NAME), configuredPercentiles(), total, transactions, points);
    }

    private static Stat stat(ListResultData values, double apdex) {
        return new Stat(String.valueOf(value(values, 0)), (long) number(values, 1), number(values, 3), number(values, 4), number(values, 7),
                number(values, 5), number(values, 6), List.of(number(values, 8), number(values, 9), number(values, 10)),
                number(values, 11), apdex);
    }

    private static ListResultData values(ResultData item) {
        return (ListResultData) ((MapResultData) item).getResult(AbstractSummaryConsumer.RESULT_VALUE_DATA);
    }

    private static Object value(ListResultData values, int index) {
        return ((ValueResultData) values.get(index)).getValue();
    }

    private static double number(ListResultData values, int index) {
        return value(values, index) instanceof Number number ? number.doubleValue() : Double.NaN;
    }

    private static long time(SampleContext context, String consumer) {
        return context.getData().get(consumer) instanceof ValueResultData data && data.getValue() instanceof Number number
                ? number.longValue() : 0;
    }
}
