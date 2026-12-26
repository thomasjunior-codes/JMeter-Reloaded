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

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Queue;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.ToDoubleFunction;

import org.apache.jmeter.assertions.AssertionResult;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.util.JMeterUtils;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;

/**
 * Aggregates samples while a test runs and renders them as the data of the HTML dashboard
 * ({@code window.JMETER_REPORT} of {@code report-template-modern}), so the same page can show a live run.
 * <p>
 * Sample threads only queue results ({@link #offer(SampleResult)}); {@link #drain()} and {@link #toJson(Run)} run on
 * one refresh thread. Time series use buckets that double in width once there are more than {@value #MAX_BUCKETS},
 * so memory stays bounded however long the test runs.
 */
final class LiveModel {
    static final int MAX_BUCKETS = 240;
    private static final long FIRST_GRANULARITY = 1000;
    private static final String TOTAL = "Total"; // $NON-NLS-1$
    private static final String ASSERTION_FAILED = "Assertion failed"; // $NON-NLS-1$
    private static final String TRANSACTION_MESSAGE = "Number of samples in transaction"; // $NON-NLS-1$
    private static final double[] PERCENTILE_STEPS = percentileSteps();

    private static final JsonFactory JSON = new JsonFactory();

    /** What the page shows about the run itself. */
    record Run(String title, boolean running, long startedAt, String testFile) {
    }

    private final Queue<SampleResult> queue = new ConcurrentLinkedQueue<>();

    private final long satisfied;
    private final long tolerated;
    private final long distributionWidth;
    private final double p1;
    private final double p2;
    private final double p3;

    private long granularity = FIRST_GRANULARITY;
    private final TreeMap<Long, Bucket> buckets = new TreeMap<>();
    private final Map<String, Totals> byLabel = new HashMap<>();
    private final Totals total = new Totals(TOTAL);
    private final Map<String, Long> errorTypes = new HashMap<>();
    private final long[] synthetic = new long[4];
    private long revision;

    LiveModel() {
        satisfied = reportLong("jmeter.reportgenerator.apdex_satisfied_threshold", 500L); // $NON-NLS-1$
        tolerated = reportLong("jmeter.reportgenerator.apdex_tolerated_threshold", 1500L); // $NON-NLS-1$
        distributionWidth = Math.max(1, reportLong(
                "jmeter.reportgenerator.graph.responseTimeDistribution.property.set_granularity", 100L)); // $NON-NLS-1$
        p1 = percentileProperty("aggregate_rpt_pct1", 90); // $NON-NLS-1$
        p2 = percentileProperty("aggregate_rpt_pct2", 95); // $NON-NLS-1$
        p3 = percentileProperty("aggregate_rpt_pct3", 99); // $NON-NLS-1$
    }

    /**
     * Reads a report generator setting: from the JMeter properties, else from {@code bin/reportgenerator.properties},
     * which the GUI does not load.
     */
    static String reportProperty(String name, String def) {
        String value = JMeterUtils.getProperty(name);
        if (value == null) {
            value = ReportDefaults.PROPERTIES.getProperty(name);
        }
        return value == null || value.contains("${") ? def : value.trim(); // $NON-NLS-1$
    }

    /** @return the configured title of a graph, or its id when there is none */
    static String graphTitle(String id) {
        return reportProperty("jmeter.reportgenerator.graph." + id + ".title", id); // $NON-NLS-1$ // $NON-NLS-2$
    }

    private static long reportLong(String name, long def) {
        try {
            return Long.parseLong(reportProperty(name, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Settings of the report generator, loaded once. */
    private static final class ReportDefaults {
        static final Properties PROPERTIES = load();

        private static Properties load() {
            Properties p = new Properties();
            File file = new File(JMeterUtils.getJMeterBinDir(), "reportgenerator.properties"); // $NON-NLS-1$
            try (InputStream in = Files.newInputStream(file.toPath())) {
                p.load(in);
            } catch (IOException | RuntimeException e) {
                // defaults apply
            }
            return p;
        }
    }

    private static double percentileProperty(String name, double def) {
        String value = JMeterUtils.getPropDefault(name, null);
        try {
            return value == null ? def : Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double[] percentileSteps() {
        double[] steps = new double[103];
        for (int i = 0; i <= 100; i++) {
            steps[i] = i;
        }
        steps[101] = 99.5;
        steps[102] = 99.9;
        Arrays.sort(steps);
        return steps;
    }

    /** Queues a sample; called by the sampler threads. */
    void offer(SampleResult result) {
        queue.add(result);
    }

    /** Forgets every sample. */
    synchronized void clear() {
        queue.clear();
        granularity = FIRST_GRANULARITY;
        buckets.clear();
        byLabel.clear();
        total.reset();
        errorTypes.clear();
        Arrays.fill(synthetic, 0);
        revision++;
    }

    /** Number of changes so far: a different value means there is something new to show. */
    synchronized long revision() {
        return revision;
    }

    /**
     * Aggregates the queued samples.
     *
     * @return {@code true} if there were any
     */
    synchronized boolean drain() {
        boolean any = false;
        SampleResult r;
        while ((r = queue.poll()) != null) {
            aggregate(r);
            any = true;
        }
        if (any) {
            revision++;
        }
        return any;
    }

    private void aggregate(SampleResult r) {
        String label = r.getSampleLabel();
        boolean ok = r.isSuccessful();
        long elapsed = r.getTime();
        long start = r.getStartTime();
        long end = r.getEndTime();
        boolean controller = r.getResponseMessage() != null && r.getResponseMessage().startsWith(TRANSACTION_MESSAGE);

        Totals t = byLabel.computeIfAbsent(label, Totals::new);
        t.controller = controller;
        String errorType = ok ? null : errorType(r);
        for (Totals x : new Totals[] {t, total}) {
            x.add(r, ok, elapsed, start, end, satisfied, tolerated, errorType);
        }
        t.distribution.merge(elapsed / distributionWidth * distributionWidth, 1L, Long::sum);
        double[] th = t.byThreads.computeIfAbsent(r.getAllThreads(), k -> new double[2]);
        th[0] += elapsed;
        th[1]++;
        if (errorType != null) {
            errorTypes.merge(errorType, 1L, Long::sum);
        }
        synthetic[!ok ? 3 : elapsed <= satisfied ? 0 : elapsed <= tolerated ? 1 : 2]++;

        long time = r.getTimeStamp();
        Bucket b = buckets.computeIfAbsent(Math.floorDiv(time, granularity) * granularity, k -> new Bucket());
        b.add(r, label, ok, controller);
        if (buckets.size() > MAX_BUCKETS) {
            coarsen();
        }
    }

    private void coarsen() {
        granularity *= 2;
        TreeMap<Long, Bucket> merged = new TreeMap<>();
        for (Map.Entry<Long, Bucket> e : buckets.entrySet()) {
            long key = Math.floorDiv(e.getKey(), granularity) * granularity;
            Bucket target = merged.get(key);
            if (target == null) {
                merged.put(key, e.getValue());
            } else {
                target.merge(e.getValue());
            }
        }
        buckets.clear();
        buckets.putAll(merged);
    }

    /** Error type the way the report names it: response code and message, or the assertion that failed. */
    static String errorType(SampleResult r) {
        String code = r.getResponseCode() == null ? "" : r.getResponseCode();
        String message = r.getResponseMessage();
        boolean codeOk = code.isEmpty() || code.startsWith("2") || code.startsWith("3"); // $NON-NLS-1$ // $NON-NLS-2$
        if (codeOk) {
            for (AssertionResult a : r.getAssertionResults()) {
                if ((a.isFailure() || a.isError()) && a.getFailureMessage() != null && !a.getFailureMessage().isEmpty()) {
                    return a.getFailureMessage();
                }
            }
            return ASSERTION_FAILED;
        }
        return message == null || message.isEmpty() ? code : code + "/" + message; // $NON-NLS-1$
    }

    /**
     * Writes the dashboard data.
     *
     * @param run what to say about the run
     * @return {@code window.JMETER_REPORT} as JSON
     */
    synchronized String toJson(Run run) {
        StringWriter out = new StringWriter(64 * 1024);
        try (JsonGenerator g = JSON.createGenerator(out)) {
            g.writeStartObject();
            g.writeStringField("title", run.title()); // $NON-NLS-1$
            g.writeStringField("testFile", run.testFile()); // $NON-NLS-1$
            g.writeNumberField("timeZoneOffset", TimeZone.getDefault().getOffset(System.currentTimeMillis())); // $NON-NLS-1$
            g.writeBooleanField("showControllersOnly", false); // $NON-NLS-1$
            g.writeBooleanField("filtersOnlySampleSeries", true); // $NON-NLS-1$
            g.writeObjectFieldStart("live"); // $NON-NLS-1$
            g.writeBooleanField("running", run.running()); // $NON-NLS-1$
            g.writeNumberField("startedAt", run.startedAt()); // $NON-NLS-1$
            g.writeNumberField("firstSample", total.count == 0 ? 0 : total.firstStart); // $NON-NLS-1$
            g.writeNumberField("lastSample", total.count == 0 ? 0 : total.lastEnd); // $NON-NLS-1$
            g.writeNumberField("granularity", granularity); // $NON-NLS-1$
            g.writeEndObject();
            if (total.count > 0) {
                writeStatistics(g);
                writeApdex(g);
                writeErrors(g);
                writeTopErrors(g);
            }
            g.writeObjectFieldStart("graphs"); // $NON-NLS-1$
            if (total.count > 0) {
                writeGraphs(g);
            }
            g.writeEndObject();
            g.writeEndObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toString();
    }

    private List<Totals> labels() {
        List<Totals> list = new ArrayList<>(byLabel.values());
        list.sort(Comparator.comparing(x -> x.label));
        return list;
    }

    private void writeStatistics(JsonGenerator g) throws IOException {
        g.writeObjectFieldStart("statistics"); // $NON-NLS-1$
        g.writeBooleanField("supportsControllersDiscrimination", true); // $NON-NLS-1$
        g.writeArrayFieldStart("titles"); // $NON-NLS-1$
        for (String title : new String[] {"Label", "#Samples", "FAIL", "Error %", "Average", "Min", "Max", "Median",
                pctTitle(p1), pctTitle(p2), pctTitle(p3), "Transactions/s", "Received", "Sent"}) { // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            g.writeString(title);
        }
        g.writeEndArray();
        g.writeObjectFieldStart("overall"); // $NON-NLS-1$
        writeStatRow(g, total);
        g.writeEndObject();
        g.writeArrayFieldStart("items"); // $NON-NLS-1$
        for (Totals t : labels()) {
            g.writeStartObject();
            writeStatRow(g, t);
            g.writeEndObject();
        }
        g.writeEndArray();
        g.writeEndObject();
    }

    private static String pctTitle(double p) {
        String n = p == Math.rint(p) ? String.valueOf((long) p) : String.valueOf(p);
        return n + "th pct"; // $NON-NLS-1$
    }

    private void writeStatRow(JsonGenerator g, Totals t) throws IOException {
        double seconds = t.seconds();
        g.writeArrayFieldStart("data"); // $NON-NLS-1$
        g.writeString(t.label);
        g.writeNumber(t.count);
        g.writeNumber(t.errors);
        g.writeNumber(t.count == 0 ? 0 : 100.0 * t.errors / t.count);
        g.writeNumber(t.count == 0 ? 0 : (double) t.sumElapsed / t.count);
        g.writeNumber(t.elapsed.min());
        g.writeNumber(t.elapsed.max());
        g.writeNumber(t.elapsed.percentile(50));
        g.writeNumber(t.elapsed.percentile(p1));
        g.writeNumber(t.elapsed.percentile(p2));
        g.writeNumber(t.elapsed.percentile(p3));
        g.writeNumber(seconds <= 0 ? 0 : t.count / seconds);
        g.writeNumber(seconds <= 0 ? 0 : t.received / 1024.0 / seconds);
        g.writeNumber(seconds <= 0 ? 0 : t.sent / 1024.0 / seconds);
        g.writeEndArray();
        g.writeBooleanField("isController", t.controller); // $NON-NLS-1$
    }

    private void writeApdex(JsonGenerator g) throws IOException {
        g.writeObjectFieldStart("apdex"); // $NON-NLS-1$
        g.writeBooleanField("supportsControllersDiscrimination", true); // $NON-NLS-1$
        g.writeObjectFieldStart("overall"); // $NON-NLS-1$
        writeApdexRow(g, total);
        g.writeEndObject();
        g.writeArrayFieldStart("items"); // $NON-NLS-1$
        for (Totals t : labels()) {
            g.writeStartObject();
            writeApdexRow(g, t);
            g.writeEndObject();
        }
        g.writeEndArray();
        g.writeEndObject();
    }

    private void writeApdexRow(JsonGenerator g, Totals t) throws IOException {
        g.writeArrayFieldStart("data"); // $NON-NLS-1$
        g.writeNumber(t.count == 0 ? 0 : (t.apdexSatisfied + t.apdexTolerated / 2.0) / t.count);
        g.writeNumber(satisfied);
        g.writeNumber(tolerated);
        g.writeString(t.label);
        g.writeEndArray();
        g.writeBooleanField("isController", t.controller); // $NON-NLS-1$
    }

    private void writeErrors(JsonGenerator g) throws IOException {
        g.writeObjectFieldStart("errors"); // $NON-NLS-1$
        g.writeBooleanField("supportsControllersDiscrimination", false); // $NON-NLS-1$
        g.writeArrayFieldStart("items"); // $NON-NLS-1$
        for (Map.Entry<String, Long> e : sortedByCount(errorTypes)) {
            g.writeStartObject();
            g.writeArrayFieldStart("data"); // $NON-NLS-1$
            g.writeString(e.getKey());
            g.writeNumber(e.getValue());
            g.writeNumber(total.errors == 0 ? 0 : 100.0 * e.getValue() / total.errors);
            g.writeNumber(100.0 * e.getValue() / total.count);
            g.writeEndArray();
            g.writeBooleanField("isController", false); // $NON-NLS-1$
            g.writeEndObject();
        }
        g.writeEndArray();
        g.writeEndObject();
    }

    private void writeTopErrors(JsonGenerator g) throws IOException {
        g.writeObjectFieldStart("topErrors"); // $NON-NLS-1$
        g.writeBooleanField("supportsControllersDiscrimination", false); // $NON-NLS-1$
        g.writeArrayFieldStart("titles"); // $NON-NLS-1$
        g.writeString("Sample"); // $NON-NLS-1$
        g.writeString("#Samples"); // $NON-NLS-1$
        g.writeString("#Errors"); // $NON-NLS-1$
        for (int i = 0; i < 5; i++) {
            g.writeString("Error"); // $NON-NLS-1$
            g.writeString("#Errors"); // $NON-NLS-1$
        }
        g.writeEndArray();
        g.writeObjectFieldStart("overall"); // $NON-NLS-1$
        writeTopErrorRow(g, total);
        g.writeEndObject();
        g.writeArrayFieldStart("items"); // $NON-NLS-1$
        for (Totals t : labels()) {
            if (t.errors == 0) {
                continue;
            }
            g.writeStartObject();
            writeTopErrorRow(g, t);
            g.writeEndObject();
        }
        g.writeEndArray();
        g.writeEndObject();
    }

    private static void writeTopErrorRow(JsonGenerator g, Totals t) throws IOException {
        g.writeArrayFieldStart("data"); // $NON-NLS-1$
        g.writeString(t.label);
        g.writeNumber(t.count);
        g.writeNumber(t.errors);
        List<Map.Entry<String, Long>> top = sortedByCount(t.errorTypes);
        for (int i = 0; i < 5; i++) {
            if (i < top.size()) {
                g.writeString(top.get(i).getKey());
                g.writeNumber(top.get(i).getValue());
            } else {
                g.writeString(""); // $NON-NLS-1$
                g.writeString(""); // $NON-NLS-1$
            }
        }
        g.writeEndArray();
        g.writeBooleanField("isController", false); // $NON-NLS-1$
    }

    private static List<Map.Entry<String, Long>> sortedByCount(Map<String, Long> map) {
        List<Map.Entry<String, Long>> list = new ArrayList<>(map.entrySet());
        list.sort(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
        return list;
    }

    // ---- graphs ----

    /** One series of a graph: its points, and whether it belongs to a transaction controller. */
    private static final class Series {
        final List<double[]> points = new ArrayList<>();
        boolean controller;
    }

    private static final class GraphWriter {
        private final JsonGenerator g;

        GraphWriter(JsonGenerator g) {
            this.g = g;
        }

        void write(String id, Map<String, Series> series, boolean discriminates, Long width) throws IOException {
            g.writeObjectFieldStart(id);
            g.writeStringField("title", graphTitle(id)); // $NON-NLS-1$
            g.writeBooleanField("custom", false); // $NON-NLS-1$
            g.writeObjectFieldStart("data"); // $NON-NLS-1$
            g.writeObjectFieldStart("result"); // $NON-NLS-1$
            g.writeBooleanField("supportsControllersDiscrimination", discriminates); // $NON-NLS-1$
            if (width != null) {
                g.writeNumberField("granularity", width); // $NON-NLS-1$
            }
            g.writeArrayFieldStart("series"); // $NON-NLS-1$
            for (Map.Entry<String, Series> e : series.entrySet()) {
                if (e.getValue().points.isEmpty()) {
                    continue;
                }
                g.writeStartObject();
                g.writeStringField("label", e.getKey()); // $NON-NLS-1$
                g.writeBooleanField("isController", e.getValue().controller); // $NON-NLS-1$
                g.writeBooleanField("isOverall", false); // $NON-NLS-1$
                g.writeArrayFieldStart("data"); // $NON-NLS-1$
                for (double[] p : e.getValue().points) {
                    g.writeStartArray();
                    g.writeNumber(p[0]);
                    g.writeNumber(round(p[1]));
                    g.writeEndArray();
                }
                g.writeEndArray();
                g.writeEndObject();
            }
            g.writeEndArray();
            g.writeEndObject();
            g.writeEndObject();
            g.writeEndObject();
        }
    }

    private static double round(double v) {
        return Math.abs(v) >= 100 ? Math.rint(v * 10) / 10 : Math.rint(v * 1000) / 1000;
    }

    private static Series series(Map<String, Series> map, String label) {
        return map.computeIfAbsent(label, k -> new Series());
    }

    private void writeGraphs(JsonGenerator g) throws IOException {
        GraphWriter w = new GraphWriter(g);
        double perSecond = granularity / 1000.0;

        // per transaction, over time
        writePerLabel(w, "responseTimesOverTime", tx -> tx.count == 0 ? Double.NaN : (double) tx.sumElapsed / tx.count); // $NON-NLS-1$
        writePerLabel(w, "latenciesOverTime", tx -> tx.count == 0 ? Double.NaN : (double) tx.sumLatency / tx.count); // $NON-NLS-1$
        writePerLabel(w, "connectTimeOverTime", tx -> tx.count == 0 ? Double.NaN : (double) tx.sumConnect / tx.count); // $NON-NLS-1$

        Map<String, Series> tps = new TreeMap<>();
        Map<String, Series> totalTps = new LinkedHashMap<>();
        Map<String, Series> hits = new LinkedHashMap<>();
        Map<String, Series> bytes = new LinkedHashMap<>();
        Map<String, Series> codes = new TreeMap<>();
        Map<String, Series> threads = new TreeMap<>();
        Map<String, Series> pctOverTime = new LinkedHashMap<>();
        Map<String, Series> rtVsRequest = new LinkedHashMap<>();
        Map<String, Series> latVsRequest = new LinkedHashMap<>();
        String[] pctLabels = {"Min", "Max", "Median", pctTitle(p1).replace(" pct", " percentile"),
                pctTitle(p2).replace(" pct", " percentile"), pctTitle(p3).replace(" pct", " percentile")};
        double[] pctValues = {0, 100, 50, p1, p2, p3};

        for (Map.Entry<Long, Bucket> e : buckets.entrySet()) {
            double x = e.getKey();
            Bucket b = e.getValue();
            long ok = 0;
            long ko = 0;
            for (Map.Entry<String, TxBucket> t : b.tx.entrySet()) {
                TxBucket tx = t.getValue();
                Series s = series(tps, t.getKey() + "-success"); // $NON-NLS-1$
                s.controller = tx.controller;
                s.points.add(new double[] {x, (tx.count - tx.errors) / perSecond});
                if (tx.errors > 0) {
                    Series f = series(tps, t.getKey() + "-failure"); // $NON-NLS-1$
                    f.controller = tx.controller;
                    f.points.add(new double[] {x, tx.errors / perSecond});
                }
                ok += tx.count - tx.errors;
                ko += tx.errors;
            }
            series(totalTps, "Transaction-success").points.add(new double[] {x, ok / perSecond}); // $NON-NLS-1$
            series(totalTps, "Transaction-failure").points.add(new double[] {x, ko / perSecond}); // $NON-NLS-1$
            series(hits, "hitsPerSecond").points.add(new double[] {x, b.hits / perSecond}); // $NON-NLS-1$
            series(bytes, "Bytes received per second").points.add(new double[] {x, b.received / perSecond}); // $NON-NLS-1$
            series(bytes, "Bytes sent per second").points.add(new double[] {x, b.sent / perSecond}); // $NON-NLS-1$
            for (Map.Entry<String, Long> c : b.codes.entrySet()) {
                series(codes, c.getKey()).points.add(new double[] {x, c.getValue() / perSecond});
            }
            for (Map.Entry<String, double[]> t : b.threads.entrySet()) {
                series(threads, t.getKey()).points.add(new double[] {x, t.getValue()[0] / t.getValue()[1]});
            }
            if (b.ok.count() > 0) {
                for (int i = 0; i < pctLabels.length; i++) {
                    series(pctOverTime, pctLabels[i]).points.add(new double[] {x, b.ok.percentile(pctValues[i])});
                }
            }
            double rate = (ok + ko) / perSecond;
            addMedian(rtVsRequest, "Successes", rate, b.ok); // $NON-NLS-1$
            addMedian(rtVsRequest, "Failures", rate, b.ko); // $NON-NLS-1$
            addMedian(latVsRequest, "Successes", rate, b.okLatency); // $NON-NLS-1$
            addMedian(latVsRequest, "Failures", rate, b.koLatency); // $NON-NLS-1$
        }
        w.write("transactionsPerSecond", tps, true, null); // $NON-NLS-1$
        w.write("totalTPS", totalTps, false, null); // $NON-NLS-1$
        w.write("hitsPerSecond", hits, false, null); // $NON-NLS-1$
        w.write("bytesThroughputOverTime", bytes, false, null); // $NON-NLS-1$
        w.write("codesPerSecond", codes, false, null); // $NON-NLS-1$
        w.write("activeThreadsOverTime", threads, false, null); // $NON-NLS-1$
        w.write("responseTimePercentilesOverTime", pctOverTime, false, null); // $NON-NLS-1$
        w.write("responseTimeVsRequest", rtVsRequest, false, null); // $NON-NLS-1$
        w.write("latencyVsRequest", latVsRequest, false, null); // $NON-NLS-1$

        // per transaction, whole run
        Map<String, Series> percentiles = new LinkedHashMap<>();
        Map<String, Series> distribution = new LinkedHashMap<>();
        Map<String, Series> vsThreads = new LinkedHashMap<>();
        for (Totals t : labels()) {
            Series p = series(percentiles, t.label);
            p.controller = t.controller;
            for (double step : PERCENTILE_STEPS) {
                p.points.add(new double[] {step, t.elapsed.percentile(step)});
            }
            Series d = series(distribution, t.label);
            d.controller = t.controller;
            t.distribution.forEach((k, v) -> d.points.add(new double[] {k, v}));
            Series v = series(vsThreads, t.label);
            v.controller = t.controller;
            t.byThreads.forEach((k, s) -> v.points.add(new double[] {k, s[0] / s[1]}));
        }
        w.write("responseTimePercentiles", percentiles, true, null); // $NON-NLS-1$
        w.write("responseTimeDistribution", distribution, true, distributionWidth); // $NON-NLS-1$
        w.write("timeVsThreads", vsThreads, true, null); // $NON-NLS-1$

        Map<String, Series> synth = new LinkedHashMap<>();
        String[] synthLabels = {
                "Requests having response time <= " + ms(satisfied), // $NON-NLS-1$
                "Requests having response time > " + ms(satisfied) + " and <= " + ms(tolerated), // $NON-NLS-1$ // $NON-NLS-2$
                "Requests having response time > " + ms(tolerated), // $NON-NLS-1$
                "Requests in error"}; // $NON-NLS-1$
        for (int i = 0; i < synthLabels.length; i++) {
            series(synth, synthLabels[i]).points.add(new double[] {i, synthetic[i]});
        }
        w.write("syntheticResponseTimeDistribution", synth, false, null); // $NON-NLS-1$
    }

    private static String ms(long v) {
        return String.format(Locale.ROOT, "%,dms", v); // $NON-NLS-1$
    }

    private static void addMedian(Map<String, Series> map, String label, double rate, Histogram h) {
        if (h.count() > 0) {
            series(map, label).points.add(new double[] {rate, h.percentile(50)});
        }
    }

    private void writePerLabel(GraphWriter w, String id, ToDoubleFunction<TxBucket> value) throws IOException {
        Map<String, Series> map = new TreeMap<>();
        for (Map.Entry<Long, Bucket> e : buckets.entrySet()) {
            for (Map.Entry<String, TxBucket> t : e.getValue().tx.entrySet()) {
                double v = value.applyAsDouble(t.getValue());
                if (!Double.isNaN(v)) {
                    Series s = series(map, t.getKey());
                    s.controller = t.getValue().controller;
                    s.points.add(new double[] {e.getKey(), v});
                }
            }
        }
        w.write(id, map, true, null);
    }

    // ---- aggregates ----

    /** Totals of one transaction, or of all of them. */
    private static final class Totals {
        final String label;
        boolean controller;
        long count;
        long errors;
        long sumElapsed;
        long received;
        long sent;
        long firstStart = Long.MAX_VALUE;
        long lastEnd = Long.MIN_VALUE;
        long apdexSatisfied;
        long apdexTolerated;
        final Histogram elapsed = new Histogram();
        final TreeMap<Long, Long> distribution = new TreeMap<>();
        final TreeMap<Integer, double[]> byThreads = new TreeMap<>();
        final Map<String, Long> errorTypes = new HashMap<>();

        Totals(String label) {
            this.label = label;
        }

        void reset() {
            count = 0;
            errors = 0;
            sumElapsed = 0;
            received = 0;
            sent = 0;
            firstStart = Long.MAX_VALUE;
            lastEnd = Long.MIN_VALUE;
            apdexSatisfied = 0;
            apdexTolerated = 0;
            elapsed.reset();
            distribution.clear();
            byThreads.clear();
            errorTypes.clear();
        }

        @SuppressWarnings("ParameterNumber")
        void add(SampleResult r, boolean ok, long time, long start, long end, long satisfied, long tolerated,
                String errorType) {
            count++;
            sumElapsed += time;
            received += r.getBytesAsLong();
            sent += r.getSentBytes();
            firstStart = Math.min(firstStart, start);
            lastEnd = Math.max(lastEnd, end);
            elapsed.add(time);
            if (ok) {
                if (time <= satisfied) {
                    apdexSatisfied++;
                } else if (time <= tolerated) {
                    apdexTolerated++;
                }
            } else {
                errors++;
                errorTypes.merge(errorType, 1L, Long::sum);
            }
        }

        double seconds() {
            return count == 0 ? 0 : Math.max(1, lastEnd - firstStart) / 1000.0;
        }
    }

    /** One transaction in one time bucket. */
    private static final class TxBucket {
        boolean controller;
        long count;
        long errors;
        long sumElapsed;
        long sumLatency;
        long sumConnect;

        void merge(TxBucket o) {
            count += o.count;
            errors += o.errors;
            sumElapsed += o.sumElapsed;
            sumLatency += o.sumLatency;
            sumConnect += o.sumConnect;
        }
    }

    /** Everything that happened in one time bucket. */
    private static final class Bucket {
        final Map<String, TxBucket> tx = new HashMap<>();
        final Histogram ok = new Histogram();
        final Histogram ko = new Histogram();
        final Histogram okLatency = new Histogram();
        final Histogram koLatency = new Histogram();
        final Map<String, Long> codes = new HashMap<>();
        final Map<String, double[]> threads = new HashMap<>();
        long hits;
        long received;
        long sent;

        void add(SampleResult r, String label, boolean success, boolean controller) {
            TxBucket t = tx.computeIfAbsent(label, k -> new TxBucket());
            t.controller = controller;
            t.count++;
            t.sumElapsed += r.getTime();
            t.sumLatency += r.getLatency();
            t.sumConnect += r.getConnectTime();
            if (success) {
                ok.add(r.getTime());
                okLatency.add(r.getLatency());
            } else {
                t.errors++;
                ko.add(r.getTime());
                koLatency.add(r.getLatency());
            }
            hits++;
            received += r.getBytesAsLong();
            sent += r.getSentBytes();
            String code = r.getResponseCode();
            codes.merge(code == null || code.isEmpty() ? "N/A" : code, 1L, Long::sum); // $NON-NLS-1$
            double[] th = threads.computeIfAbsent(threadGroup(r.getThreadName()), k -> new double[2]);
            th[0] += r.getGroupThreads();
            th[1]++;
        }

        void merge(Bucket o) {
            o.tx.forEach((k, v) -> tx.merge(k, v, (a, b) -> {
                a.merge(b);
                return a;
            }));
            ok.addAll(o.ok);
            ko.addAll(o.ko);
            okLatency.addAll(o.okLatency);
            koLatency.addAll(o.koLatency);
            o.codes.forEach((k, v) -> codes.merge(k, v, Long::sum));
            o.threads.forEach((k, v) -> threads.merge(k, v, (a, b) -> new double[] {a[0] + b[0], a[1] + b[1]}));
            hits += o.hits;
            received += o.received;
            sent += o.sent;
        }
    }

    /** Thread group of a thread name such as {@code "Buyers 1-3"}. */
    static String threadGroup(String threadName) {
        if (threadName == null) {
            return ""; // $NON-NLS-1$
        }
        int space = threadName.lastIndexOf(' ');
        return space > 0 ? threadName.substring(0, space) : threadName;
    }

}
