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

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.jmeter.report.processor.SampleContext;
import org.apache.jmeter.util.JMeterUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;

/** Judges a run by the {@link AnalysisConfiguration}, for the report and for the exit code of JMeter. */
public final class RunAnalysis {
    /** Name of the figures of the run in the data of the templates. */
    public static final String DATA_RUN = "runData"; // $NON-NLS-1$
    /** Name of the analysis in the data of the templates. */
    public static final String DATA_ANALYSIS = "runAnalysis"; // $NON-NLS-1$

    private static final Logger log = LoggerFactory.getLogger(RunAnalysis.class);
    private static final String RUN_FILE = "content/js/run-data.json"; // $NON-NLS-1$
    private static final String STATISTICS_FILE = "statistics.json"; // $NON-NLS-1$
    /** Columns of the response time heat map. */
    private static final int HEAT_COLUMNS = 90;
    /** Upper ends of the ranges of the heat map in milliseconds. */
    private static final double[] HEAT_ROWS = {5, 10, 20, 50, 100, 200, 350, 500, 750, 1000, 1500, 2000, 3000, 5000, 10_000, 20_000, 60_000,
            Double.POSITIVE_INFINITY};
    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .addModule(new SimpleModule()
                    .addSerializer(Double.class, new NumberWriter())
                    .addSerializer(double.class, new NumberWriter())
                    .addDeserializer(double.class, new NumberReader()))
            .build();

    /** Reads a results file into a context, with the same filters as the run that the report is for. */
    @FunctionalInterface
    public interface ResultsReader {
        /**
         * Reads a results file.
         *
         * @param file a results file in CSV format
         * @return the data that the consumers of the report collected
         * @throws Exception when the file cannot be read
         */
        SampleContext read(File file) throws Exception;
    }

    /** Heat map: samples per time and response time. */
    private record Heat(List<Long> times, List<Double> rows, List<long[]> cells) {
    }

    private final AnalysisConfiguration configuration;
    private final RunData run;
    private final List<Limit.Result> limits = new ArrayList<>();
    private Comparison comparison;
    private String baselineProblem;

    /**
     * Judges a run.
     *
     * @param configuration what to look at
     * @param file results file of the run
     * @param context data that the consumers of the report collected
     * @param reader reads the results file of a baseline
     */
    public RunAnalysis(AnalysisConfiguration configuration, File file, SampleContext context, ResultsReader reader) {
        this.configuration = configuration;
        run = RunData.of(file.getName(), context);
        configuration.limits().forEach(limit -> limits.addAll(limit.check(run)));
        if (configuration.baseline() != null) {
            compare(reader);
        }
        Timeline timeline = context.getData().get(TimelineConsumer.NAME) instanceof Timeline t ? t : new Timeline();
        Map<String, Object> analysis = new LinkedHashMap<>();
        analysis.put("limits", limits.isEmpty() ? null : limits); // $NON-NLS-1$
        analysis.put("comparison", comparison); // $NON-NLS-1$
        analysis.put("baselineProblem", baselineProblem); // $NON-NLS-1$
        analysis.put("profile", configuration.testType() == null ? null // $NON-NLS-1$
                : Findings.of(configuration.testType(), timeline, configuration.limits(), configuration.percentiles()));
        analysis.put("points", run.points()); // $NON-NLS-1$
        analysis.put("heat", heat(timeline)); // $NON-NLS-1$
        context.getData().put(DATA_RUN, json(run));
        context.getData().put(DATA_ANALYSIS, json(analysis));
    }

    private void compare(ResultsReader reader) {
        File file = configuration.baseline();
        try {
            RunData baseline = readBaseline(file, reader);
            if (baseline.total() == null || baseline.total().samples() == 0) {
                throw new IOException("it holds no samples"); // $NON-NLS-1$
            }
            comparison = Comparison.of(baseline, run, configuration.tolerance());
        } catch (Exception e) {
            // the report of the run is still worth having
            log.error("Cannot read the baseline {}", file.getAbsolutePath(), e);
            baselineProblem = "Cannot read the baseline " + file + ": " + e.getMessage(); // $NON-NLS-1$ // $NON-NLS-2$
        }
    }

    private static RunData readBaseline(File file, ResultsReader reader) throws Exception {
        if (!file.exists()) {
            throw new IOException("there is no such file or folder"); // $NON-NLS-1$
        }
        if (!file.isDirectory()) {
            return RunData.of(file.getName(), reader.read(file));
        }
        File data = new File(file, RUN_FILE);
        if (data.isFile()) {
            return JSON.readValue(data, RunData.class);
        }
        File statistics = new File(file, STATISTICS_FILE);
        if (statistics.isFile()) {
            return fromStatistics(file.getName(), JSON.readTree(statistics));
        }
        throw new IOException("the folder has no JMeter report"); // $NON-NLS-1$
    }

    /** Reports of older versions only have the statistics table. */
    private static RunData fromStatistics(String name, JsonNode statistics) {
        String totalName = JMeterUtils.getResString("reportgenerator_summary_total"); // $NON-NLS-1$
        RunData.Stat total = null;
        List<RunData.Stat> transactions = new ArrayList<>();
        for (JsonNode node : statistics) {
            RunData.Stat stat = new RunData.Stat(node.path("transaction").asText(), node.path("sampleCount").asLong(), // $NON-NLS-1$ // $NON-NLS-2$
                    number(node, "errorPct"), number(node, "meanResTime"), number(node, "medianResTime"), number(node, "minResTime"),
                    number(node, "maxResTime"), List.of(number(node, "pct1ResTime"), number(node, "pct2ResTime"), number(node, "pct3ResTime")),
                    number(node, "throughput"), Double.NaN); // $NON-NLS-1$
            if (stat.name().equals(totalName)) {
                total = stat;
            } else {
                transactions.add(stat);
            }
        }
        return new RunData(name, 0, 0, RunData.configuredPercentiles(), total, transactions, List.of());
    }

    private static double number(JsonNode node, String field) {
        return node.path(field).asDouble(Double.NaN);
    }

    private static Heat heat(Timeline timeline) {
        List<Long> times = new ArrayList<>();
        List<long[]> cells = new ArrayList<>();
        for (Timeline.Slice slice : timeline.slices(HEAT_COLUMNS)) {
            double from = Double.NEGATIVE_INFINITY;
            for (int row = 0; row < HEAT_ROWS.length; row++) {
                long count = slice.count(from, HEAT_ROWS[row]);
                if (count > 0) {
                    cells.add(new long[] {times.size(), row, count});
                }
                from = HEAT_ROWS[row];
            }
            times.add(slice.start());
        }
        List<Double> rows = new ArrayList<>();
        for (double row : HEAT_ROWS) {
            rows.add(row);
        }
        return new Heat(times, rows, cells);
    }

    /** Whether a limit was missed. */
    private boolean missedLimits() {
        return limits.stream().anyMatch(result -> !result.passed());
    }

    /**
     * Exit code for JMeter.
     *
     * @return 0 when the run kept all limits, or has none
     */
    public int getExitCode() {
        return missedLimits() ? configuration.exitCode() : 0;
    }

    /**
     * Results of the limits and the comparison for the console.
     *
     * @return lines of text; none when neither is set
     */
    public List<String> getSummary() {
        List<String> lines = new ArrayList<>();
        if (!limits.isEmpty()) {
            long missed = limits.stream().filter(result -> !result.passed()).count();
            lines.add("Limits: " + (missed == 0
                    ? "PASSED, " + limits.size() + " of " + limits.size() + " kept"
                    : "FAILED, " + missed + " of " + limits.size() + " missed"));
            for (Limit.Result result : limits) {
                // plain ASCII: consoles differ in their encoding
                lines.add("  " + (result.passed() ? "ok    " : "MISSED") + " " + (result.transaction() == null ? "" : result.transaction() + ": ")
                        + result.metric() + " " + result.actual().replace("–", "unknown") // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
                        + " (limit " + result.limit().replace("≤", "<=").replace("≥", ">=") + ")");
            }
        }
        if (comparison != null) {
            lines.add("Compared with " + comparison.baseline() + ": " + count(Comparison.State.SLOWER) + " slower, "
                    + count(Comparison.State.FASTER) + " faster, " + count(Comparison.State.ERRORS) + " with more errors");
        } else if (baselineProblem != null) {
            lines.add(baselineProblem);
        }
        return lines;
    }

    private long count(Comparison.State state) {
        return comparison.rows().stream().filter(row -> row.state() == state).count();
    }

    private static String json(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Writes numbers with three decimals, and unknown ones as null. */
    private static final class NumberWriter extends StdSerializer<Double> {
        private static final long serialVersionUID = 1L;

        NumberWriter() {
            super(Double.class);
        }

        @Override
        public void serialize(Double value, JsonGenerator generator, SerializerProvider provider) throws IOException {
            if (value.isNaN() || value.isInfinite()) {
                generator.writeNull();
            } else {
                generator.writeNumber(Metric.number(value, 3));
            }
        }
    }

    /** Reads null as an unknown number, not as 0. */
    private static final class NumberReader extends StdDeserializer<Double> {
        private static final long serialVersionUID = 1L;

        NumberReader() {
            super(double.class);
        }

        @Override
        public Double deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            return parser.getDoubleValue();
        }

        @Override
        public Double getNullValue(DeserializationContext context) {
            return Double.NaN;
        }
    }
}
