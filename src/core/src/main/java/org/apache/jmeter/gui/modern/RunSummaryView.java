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

package org.apache.jmeter.gui.modern;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.Timer;

import org.apache.jmeter.threads.JMeterContextService;
import org.apache.jmeter.util.JMeterUtils;

import com.formdev.flatlaf.util.UIScale;

/** Live figures of the running test: key figures and two charts of the last minute. */
final class RunSummaryView extends Surface {
    private static final long serialVersionUID = 1L;

    private final StatTile samples = new StatTile(res("modern_stat_samples"), "stack-2", // $NON-NLS-1$ // $NON-NLS-2$
            () -> ModernColors.palette(ModernColors.BLUE));
    private final StatTile throughput = new StatTile(res("modern_stat_throughput"), "activity", // $NON-NLS-1$ // $NON-NLS-2$
            ModernColors::accent);
    private final StatTile response = new StatTile(res("modern_stat_response"), "clock", // $NON-NLS-1$ // $NON-NLS-2$
            () -> ModernColors.palette(ModernColors.AMBER));
    private final StatTile errors = new StatTile(res("modern_stat_errors"), "alert-triangle", // $NON-NLS-1$ // $NON-NLS-2$
            () -> ModernColors.palette(ModernColors.RED));
    private final StatTile threads = new StatTile(res("modern_stat_threads"), "users", // $NON-NLS-1$ // $NON-NLS-2$
            () -> ModernColors.palette(ModernColors.TEAL));
    private final Sparkline throughputChart = new Sparkline(res("modern_chart_throughput"), // $NON-NLS-1$
            ModernColors::accent);
    private final Sparkline responseChart = new Sparkline(res("modern_chart_response"), // $NON-NLS-1$
            () -> ModernColors.palette(ModernColors.AMBER));
    private final JLabel hint = new JLabel(res("modern_run_empty"), SwingConstants.CENTER); // $NON-NLS-1$
    private final Timer timer = new Timer(1000, e -> refresh());
    private final Surface tiles = new Surface(new GridLayout(1, 5, UIScale.scale(12), 0), ModernColors::editor);
    private final Surface charts = new Surface(new GridLayout(1, 2, UIScale.scale(12), 0), ModernColors::editor);

    RunSummaryView() {
        super(new BorderLayout(0, UIScale.scale(12)), ModernColors::editor);
        setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        tiles.add(samples);
        tiles.add(throughput);
        tiles.add(response);
        tiles.add(errors);
        tiles.add(threads);
        add(tiles, BorderLayout.NORTH);

        charts.add(throughputChart);
        charts.add(responseChart);
        add(charts, BorderLayout.CENTER);
        hint.setForeground(null);
        add(hint, BorderLayout.SOUTH);
        timer.start();
        refresh();
    }

    /**
     * Arranges the view for a narrow column, beside the editor: figures two per line and charts one above
     * the other; or for a wide strip under it.
     *
     * @param narrow whether the view is narrow
     */
    void setNarrow(boolean narrow) {
        int gap = UIScale.scale(12);
        tiles.setLayout(narrow ? new GridLayout(0, 2, gap, gap) : new GridLayout(1, 5, gap, 0));
        charts.setLayout(narrow ? new GridLayout(2, 1, 0, gap) : new GridLayout(1, 2, gap, 0));
        revalidate();
    }

    private static String res(String key) {
        return JMeterUtils.getResString(key);
    }

    void refresh() {
        if (!isShowing()) {
            return;
        }
        LiveRunStats.Snapshot s = LiveRunStats.getInstance().snapshot();
        boolean hasData = s.samples > 0 || s.running;
        hint.setVisible(!hasData);
        hint.setForeground(ModernColors.muted());
        if (!hasData) {
            return;
        }
        samples.setValue(String.format(Locale.getDefault(), "%,d", s.samples), ModernColors::foreground); // $NON-NLS-1$
        throughput.setValue(String.format(Locale.getDefault(), "%.1f/s", s.throughput), // $NON-NLS-1$
                ModernColors::foreground);
        response.setValue(String.format(Locale.getDefault(), "%.0f ms", s.averageMillis), // $NON-NLS-1$
                ModernColors::foreground);
        double errorPercent = s.errorPercent();
        errors.setValue(String.format(Locale.getDefault(), "%.2f%%", errorPercent), // $NON-NLS-1$
                errorPercent > 0 ? () -> ModernColors.palette(ModernColors.RED) : ModernColors::foreground);
        threads.setValue(JMeterContextService.getNumberOfThreads() + " / " // $NON-NLS-1$
                + JMeterContextService.getTotalThreads(), ModernColors::foreground);

        double[] tps = s.throughputSeries();
        double[] rt = s.responseSeries();
        throughputChart.setValues(tps, String.format(Locale.getDefault(), "%.0f/s", tps[tps.length - 1])); // $NON-NLS-1$
        double lastRt = rt[rt.length - 1];
        responseChart.setValues(rt, Double.isNaN(lastRt) ? "–" // $NON-NLS-1$
                : String.format(Locale.getDefault(), "%.0f ms", lastRt)); // $NON-NLS-1$
    }
}
