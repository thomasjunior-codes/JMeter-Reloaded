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

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.event.HierarchyEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.apache.jmeter.gui.GUIMenuSortOrder;
import org.apache.jmeter.gui.GuiPackage;
import org.apache.jmeter.gui.TestElementMetadata;
import org.apache.jmeter.samplers.Clearable;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jmeter.util.JMeterUtils;
import org.apache.jmeter.visualizers.gui.AbstractVisualizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Live dashboard: the HTML dashboard of the report generator, inside JMeter, updated every second while a test
 * runs. In the modern window it opens in a tab when a test starts.
 */
@GUIMenuSortOrder(1)
@TestElementMetadata(labelResource = "live_dashboard_title")
public class LiveDashboardGui extends AbstractVisualizer implements Clearable {
    private static final long serialVersionUID = 1L;
    private static final Logger log = LoggerFactory.getLogger(LiveDashboardGui.class);

    private static final long REFRESH_MILLIS = 1000;
    /** Seconds without news, after a run, before the refresh task stops (it restarts with the next sample). */
    private static final int IDLE_TICKS = 30;

    private static final ScheduledExecutorService REFRESH = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "live-dashboard"); // $NON-NLS-1$
        t.setDaemon(true);
        return t;
    });

    private final transient LiveModel model = new LiveModel();
    private final JPanel body = new JPanel(new BorderLayout());
    private transient LiveWebView view;
    private transient volatile ScheduledFuture<?> refresh;
    private volatile String title;

    private volatile boolean showing;
    private volatile boolean running;
    private volatile long startedAt;
    private volatile boolean forceShow;
    // Used by the refresh thread only
    private long shownRevision = -1;
    private int idleTicks;

    public LiveDashboardGui() {
        super();
        setLayout(new BorderLayout());
        setBorder(makeBorder());
        add(makeTitlePanel(), BorderLayout.NORTH);
        body.setPreferredSize(new Dimension(480, 360));
        add(body, BorderLayout.CENTER);
        // The web view starts when the editor is first shown: JMeter creates editors it never shows
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                showing = isShowing();
                if (showing) {
                    ensureView();
                    forceShow = true;
                    ensureRefresh();
                }
            }
        });
    }

    @Override
    protected Container makeTitlePanel() {
        Container panel = super.makeTitlePanel();
        // Results are written by the other listeners; the dashboard keeps the editor for the charts
        Component files = getFilePanel();
        if (files.getParent() != null) {
            files.getParent().remove(files);
        }
        return panel;
    }

    @Override
    public String getLabelResource() {
        return "live_dashboard_title"; // $NON-NLS-1$
    }

    @Override
    public TestElement createTestElement() {
        LiveDashboard element = new LiveDashboard();
        modifyTestElement(element);
        return element;
    }

    @Override
    public void configure(TestElement el) {
        super.configure(el);
        title = el.getName();
    }

    @Override
    public void modifyTestElement(TestElement c) {
        super.modifyTestElement(c);
        title = c.getName();
        forceShow = true;
    }

    private void ensureView() {
        if (view != null || body.getComponentCount() > 0) {
            return;
        }
        try {
            view = new LiveWebView(LivePage.build(JMeterUtils.getResString("live_dashboard_title"), isDark())); // $NON-NLS-1$
            body.add(view.component(), BorderLayout.CENTER);
            PropertyChangeListener lafListener = evt -> {
                if ("lookAndFeel".equals(evt.getPropertyName()) && view != null) { // $NON-NLS-1$
                    SwingUtilities.invokeLater(() -> view.setDark(isDark()));
                }
            };
            UIManager.addPropertyChangeListener(lafListener);
        } catch (IOException e) {
            log.warn("Live dashboard template is not usable", e); // $NON-NLS-1$
            showMessage(JMeterUtils.getResString("live_dashboard_no_template") // $NON-NLS-1$
                    .replace("{0}", LivePage.templateDir().getPath())); // $NON-NLS-1$
        } catch (LinkageError e) {
            log.warn("JavaFX is not available, the live dashboard cannot be shown", e); // $NON-NLS-1$
            showMessage(JMeterUtils.getResString("live_dashboard_no_javafx")); // $NON-NLS-1$
        }
        body.revalidate();
        body.repaint();
    }

    private void showMessage(String text) {
        JLabel label = new JLabel("<html><div style='text-align:center'>" + LivePage.escape(text) + "</div></html>", // $NON-NLS-1$
                SwingConstants.CENTER);
        label.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        body.add(label, BorderLayout.CENTER);
    }

    private static boolean isDark() {
        Color bg = UIManager.getColor("Panel.background"); // $NON-NLS-1$
        if (bg == null) {
            return false;
        }
        double luminance = (0.2126 * bg.getRed() + 0.7152 * bg.getGreen() + 0.0722 * bg.getBlue()) / 255;
        return luminance < 0.5;
    }

    /** Starts the refresh task if it is not running. */
    private void ensureRefresh() {
        if (refresh != null) {
            return;
        }
        synchronized (this) {
            if (refresh == null) {
                idleTicks = 0;
                refresh = REFRESH.scheduleWithFixedDelay(this::tick, 0, REFRESH_MILLIS, TimeUnit.MILLISECONDS);
            }
        }
    }

    private void tick() {
        try {
            boolean news = model.drain();
            long revision = model.revision();
            boolean changed = revision != shownRevision || forceShow;
            if (changed && showing && view != null) {
                forceShow = false;
                shownRevision = revision;
                view.show(model.toJson(run()));
            }
            idleTicks = news || running || changed ? 0 : idleTicks + 1;
            if (idleTicks > IDLE_TICKS) {
                synchronized (this) {
                    refresh.cancel(false);
                    refresh = null;
                }
            }
        } catch (RuntimeException e) {
            log.warn("Live dashboard refresh failed", e); // $NON-NLS-1$
        }
    }

    private LiveModel.Run run() {
        String file = null;
        GuiPackage gui = GuiPackage.getInstance();
        if (gui != null && gui.getTestPlanFile() != null) {
            file = new File(gui.getTestPlanFile()).getName();
        }
        String name = title;
        if (name == null || name.isBlank()) {
            name = JMeterUtils.getResString("live_dashboard_title"); // $NON-NLS-1$
        }
        return new LiveModel.Run(name, running, startedAt, file);
    }

    /** Called by {@link LiveDashboard} when a run starts. */
    void runStarted() {
        model.clear();
        startedAt = System.currentTimeMillis();
        running = true;
        forceShow = true;
        ensureRefresh();
    }

    /** Called by {@link LiveDashboard} when a run ends. */
    void runEnded() {
        running = false;
        forceShow = true;
        ensureRefresh();
    }

    @Override
    public void add(SampleResult sample) {
        model.offer(sample);
        ensureRefresh();
    }

    @Override
    public void clearData() {
        model.clear();
        forceShow = true;
        ensureRefresh();
    }
}
