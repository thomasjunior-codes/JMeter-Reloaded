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

import javax.swing.JComponent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Scene;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;

/**
 * The dashboard page in a JavaFX web view, embedded in Swing. Every use of JavaFX is in this class, so the rest of
 * the dashboard loads even when JavaFX is missing.
 * <p>
 * Create it on the Swing thread. Updates are handed to the JavaFX thread; when they come faster than the page draws
 * them, only the latest is drawn.
 */
final class LiveWebView {
    private static final Logger log = LoggerFactory.getLogger(LiveWebView.class);

    private final JFXPanel panel;
    // The fields below are used on the JavaFX thread only
    private WebEngine engine;
    private boolean loaded;
    private String pendingData;
    private String pendingTheme;

    LiveWebView(String html) {
        // Keep JavaFX running when the last view is hidden: JMeter shows the editor again later
        Platform.setImplicitExit(false);
        panel = new JFXPanel();
        Platform.runLater(() -> {
            WebView view = new WebView();
            view.setContextMenuEnabled(false);
            engine = view.getEngine();
            engine.setOnError(e -> log.warn("Live dashboard page error: {}", e.getMessage())); // $NON-NLS-1$
            engine.getLoadWorker().stateProperty().addListener((o, old, state) -> {
                if (state == Worker.State.SUCCEEDED) {
                    loaded = true;
                    flush();
                } else if (state == Worker.State.FAILED) {
                    log.warn("Live dashboard page did not load", engine.getLoadWorker().getException()); // $NON-NLS-1$
                }
            });
            engine.loadContent(html);
            panel.setScene(new Scene(view));
        });
    }

    JComponent component() {
        return panel;
    }

    /**
     * Shows new data.
     *
     * @param json {@code window.JMETER_REPORT} as JSON
     */
    void show(String json) {
        Platform.runLater(() -> {
            pendingData = json;
            flush();
        });
    }

    /**
     * Switches the page between the light and the dark theme, with the colors of JMeter's look and feel.
     *
     * @param dark   whether to use the dark theme
     * @param colors CSS custom properties of the page as a JSON object, see {@link LiveTheme#colors()}
     */
    void setTheme(boolean dark, String colors) {
        Platform.runLater(() -> {
            pendingTheme = (dark ? "'dark'" : "'light'") + ", " + colors; // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$
            flush();
        });
    }

    private void flush() {
        if (!loaded) {
            return;
        }
        try {
            if (pendingTheme != null) {
                // cleared first: a theme that fails must not hold back the data
                String theme = pendingTheme;
                pendingTheme = null;
                engine.executeScript("window.JMeterDashboard && JMeterDashboard.setTheme(" + theme + ")"); // $NON-NLS-1$ // $NON-NLS-2$
            }
            if (pendingData != null) {
                String data = pendingData;
                pendingData = null;
                engine.executeScript("window.JMeterDashboard && JMeterDashboard.update(" + data + ")"); // $NON-NLS-1$ // $NON-NLS-2$
            }
        } catch (RuntimeException e) {
            log.warn("Live dashboard update failed", e); // $NON-NLS-1$
        }
    }
}
