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
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.jmeter.util.JMeterUtils;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;

/**
 * Builds the live page from the HTML dashboard template ({@code bin/report-template-modern}), so the live view and
 * the generated report are the same page. Styles and scripts are inlined: the page needs no file access.
 */
final class LivePage {
    static final String TEMPLATE_DIR = "report-template-modern"; // $NON-NLS-1$

    private static final String TITLE = "${reportTitle!\"Apache JMeter Dashboard\"}"; // $NON-NLS-1$
    private static final String CSS = "<link rel=\"stylesheet\" href=\"content/css/report.css\">"; // $NON-NLS-1$
    private static final String ECHARTS = "<script src=\"content/vendor/echarts/echarts.min.js\"></script>"; // $NON-NLS-1$
    private static final String DATA = "<script src=\"content/js/report-data.js\"></script>"; // $NON-NLS-1$
    private static final String REPORT = "<script src=\"content/js/report.js\"></script>"; // $NON-NLS-1$
    private static final Pattern GRAPH = Pattern.compile("data-graph=\"([A-Za-z]+)\""); // $NON-NLS-1$
    private static final String HTML = "<html lang=\"en\">"; // $NON-NLS-1$

    /**
     * The web view of JavaFX draws everything that follows {@code setTransform} inside a clip area shifted by the
     * corner of that area, so the lines of the charts left their axes. The same change made relative to the current
     * transform is drawn correctly.
     */
    private static final String CANVAS_FIX = String.join("\n", // $NON-NLS-1$
            "(function () {", // $NON-NLS-1$
            "  var p = CanvasRenderingContext2D.prototype, set = p.setTransform;", // $NON-NLS-1$
            "  p.setTransform = function (a, b, c, d, e, f) {", // $NON-NLS-1$
            "    var m = this.getTransform && this.getTransform(), k = m && m.a * m.d - m.b * m.c;", // $NON-NLS-1$
            "    if (!k || arguments.length !== 6) { return set.apply(this, arguments); }", // $NON-NLS-1$
            "    this.transform((m.d * a - m.c * b) / k, (m.a * b - m.b * a) / k,", // $NON-NLS-1$
            "        (m.d * c - m.c * d) / k, (m.a * d - m.b * c) / k,", // $NON-NLS-1$
            "        (m.d * (e - m.e) - m.c * (f - m.f)) / k, (m.a * (f - m.f) - m.b * (e - m.e)) / k);", // $NON-NLS-1$
            "  };", // $NON-NLS-1$
            "}());"); // $NON-NLS-1$

    private LivePage() {
    }

    static File templateDir() {
        return new File(JMeterUtils.getJMeterBinDir(), TEMPLATE_DIR);
    }

    /**
     * Builds the page.
     *
     * @param title title of the dashboard
     * @param dark  whether to start in the dark theme
     * @return the HTML of the page
     * @throws IOException when the template is missing or not the expected one
     */
    static String build(String title, boolean dark) throws IOException {
        File dir = templateDir();
        String html = read(new File(dir, "index.html.fmkr")); // $NON-NLS-1$
        // The FreeMarker license comment
        if (html.startsWith("<#--")) { // $NON-NLS-1$
            html = html.substring(html.indexOf("-->") + 3).stripLeading(); // $NON-NLS-1$
        }
        html = replace(html, TITLE, escape(title));
        html = replace(html, HTML, "<html lang=\"en\" class=\"live\" data-theme-choice=\"" // $NON-NLS-1$
                + (dark ? "dark" : "light") + "\" data-theme=\"" + (dark ? "dark" : "light") + "\">");
        html = replace(html, CSS, "<style>\n" + read(new File(dir, "content/css/report.css")) + "\n</style>"); // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
        html = replace(html, ECHARTS, script(CANVAS_FIX) + "\n" // $NON-NLS-1$
                + script(read(new File(dir, "content/vendor/echarts/echarts.min.js")))); // $NON-NLS-1$
        html = replace(html, DATA, script("window.JMETER_REPORT = { title: \"\", live: { running: false }, graphs: {}, graphTitles: " // $NON-NLS-1$
                + graphTitles(html) + " };")); // $NON-NLS-1$
        html = replace(html, REPORT, script(read(new File(dir, "content/js/report.js")))); // $NON-NLS-1$
        return html;
    }

    /** The configured titles of the graphs on the page, as JSON: shown until the first samples arrive. */
    private static String graphTitles(String html) throws IOException {
        Set<String> ids = new TreeSet<>();
        Matcher matcher = GRAPH.matcher(html);
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        StringWriter out = new StringWriter();
        try (JsonGenerator g = new JsonFactory().createGenerator(out)) {
            g.writeStartObject();
            for (String id : ids) {
                String title = LiveModel.graphTitle(id);
                if (!title.equals(id)) {
                    g.writeStringField(id, title);
                }
            }
            g.writeEndObject();
        }
        return out.toString();
    }

    private static String read(File file) throws IOException {
        return Files.readString(file.toPath(), StandardCharsets.UTF_8);
    }

    private static String replace(String html, String what, String with) throws IOException {
        if (!html.contains(what)) {
            throw new IOException("The dashboard template " + templateDir() + " does not contain " + what); // $NON-NLS-1$ // $NON-NLS-2$
        }
        return html.replace(what, with);
    }

    private static String script(String js) {
        // "</script" inside the code would end the element early
        return "<script>\n" + js.replace("</script", "<\\/script") + "\n</script>"; // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$ // $NON-NLS-4$
    }

    static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
