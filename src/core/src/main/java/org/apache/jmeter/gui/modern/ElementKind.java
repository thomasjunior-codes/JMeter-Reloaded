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

import java.awt.Color;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import javax.swing.Icon;

import org.apache.jmeter.assertions.Assertion;
import org.apache.jmeter.config.ConfigElement;
import org.apache.jmeter.control.Controller;
import org.apache.jmeter.control.TestFragmentController;
import org.apache.jmeter.processor.PostProcessor;
import org.apache.jmeter.processor.PreProcessor;
import org.apache.jmeter.samplers.SampleListener;
import org.apache.jmeter.samplers.Sampler;
import org.apache.jmeter.testelement.NonTestElement;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jmeter.testelement.TestPlan;
import org.apache.jmeter.threads.AbstractThreadGroup;
import org.apache.jmeter.visualizers.Visualizer;

/**
 * Kind of a test element, as shown in the explorer: an icon and a color per family (samplers, controllers,
 * timers, ...), a few more specific icons, and a method badge for HTTP requests.
 * <p>
 * Classification uses the element interfaces, so elements from plugins get a sensible icon too.
 */
enum ElementKind {
    TEST_PLAN("flask", ModernColors.BLUE), // $NON-NLS-1$
    THREAD_GROUP("users", null), // $NON-NLS-1$
    FRAGMENT("puzzle", ModernColors.VIOLET), // $NON-NLS-1$
    SAMPLER("bolt", ModernColors.ORANGE), // $NON-NLS-1$
    CONTROLLER("git-branch", ModernColors.VIOLET), // $NON-NLS-1$
    CONFIG("adjustments", ModernColors.TEAL), // $NON-NLS-1$
    ASSERTION("circle-check", ModernColors.GREEN), // $NON-NLS-1$
    TIMER("clock", ModernColors.AMBER), // $NON-NLS-1$
    PRE_PROCESSOR("chevrons-right", ModernColors.TEAL), // $NON-NLS-1$
    POST_PROCESSOR("filter", ModernColors.TEAL), // $NON-NLS-1$
    LISTENER("chart-bar", ModernColors.BLUE), // $NON-NLS-1$
    NON_TEST("player-record", ModernColors.RED), // $NON-NLS-1$
    OTHER("point", null); // $NON-NLS-1$

    /** Property holding the HTTP method of HTTP samplers. */
    static final String HTTP_METHOD_PROPERTY = "HTTPSampler.method"; // $NON-NLS-1$

    /** Element families, checked in this order: the first interface an element implements wins. */
    private static final Map<Class<?>, ElementKind> FAMILIES = new LinkedHashMap<>();

    static {
        FAMILIES.put(TestPlan.class, TEST_PLAN);
        FAMILIES.put(AbstractThreadGroup.class, THREAD_GROUP);
        FAMILIES.put(TestFragmentController.class, FRAGMENT);
        FAMILIES.put(Sampler.class, SAMPLER);
        FAMILIES.put(Controller.class, CONTROLLER);
        FAMILIES.put(Assertion.class, ASSERTION);
        FAMILIES.put(org.apache.jmeter.timers.Timer.class, TIMER);
        FAMILIES.put(PreProcessor.class, PRE_PROCESSOR);
        FAMILIES.put(PostProcessor.class, POST_PROCESSOR);
        FAMILIES.put(ConfigElement.class, CONFIG);
        FAMILIES.put(SampleListener.class, LISTENER);
        FAMILIES.put(Visualizer.class, LISTENER);
        FAMILIES.put(NonTestElement.class, NON_TEST);
    }

    /** More specific icons, keyed by element class or GUI class simple name. */
    private static final Map<String, String> SPECIFIC_ICONS = Map.ofEntries(
            Map.entry("LoopController", "repeat"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("ForeachController", "repeat"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("WhileController", "refresh"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("IfController", "arrows-split"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("SwitchController", "arrows-split"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("TransactionController", "stack-2"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("ModuleController", "puzzle"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("IncludeController", "puzzle"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("JDBCSampler", "database"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("JDBCDataSource", "database"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("FTPSampler", "file-upload"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("SmtpSampler", "send"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("PublisherSampler", "message"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("SubscriberSampler", "message"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("JMSSampler", "message"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("TCPSampler", "world-www"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("JSR223Sampler", "code"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("BeanShellSampler", "code"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("DebugSampler", "code"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("JSR223PreProcessor", "code"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("JSR223PostProcessor", "code"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("CSVDataSet", "file-spreadsheet"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("HeaderManager", "list-details"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("CookieManager", "cookie"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("ArgumentsPanel", "variable"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("HttpDefaultsGui", "world"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("ViewResultsFullVisualizer", "list-search"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("TableVisualizer", "table"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("SummaryReport", "table"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("StatVisualizer", "table"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("LiveDashboardGui", "activity"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("ProxyControl", "player-record"), // $NON-NLS-1$ // $NON-NLS-2$
            Map.entry("ProxyControlGui", "player-record") // $NON-NLS-1$ // $NON-NLS-2$
    );

    private final String iconName;
    private final String colorKey;

    ElementKind(String iconName, String colorKey) {
        this.iconName = iconName;
        this.colorKey = colorKey;
    }

    Supplier<Color> color() {
        if (colorKey == null) {
            return this == THREAD_GROUP ? ModernColors::accent : ModernColors::muted;
        }
        return () -> ModernColors.palette(colorKey);
    }

    static ElementKind of(TestElement te) {
        for (Map.Entry<Class<?>, ElementKind> family : FAMILIES.entrySet()) {
            if (family.getKey().isInstance(te)) {
                return family.getValue();
            }
        }
        return OTHER;
    }

    /**
     * Icon for an element: the HTTP method badge for HTTP requests, else a specific or a family icon.
     *
     * @param te the element
     * @param size icon size in unscaled pixels
     * @return the icon
     */
    static Icon iconFor(TestElement te, int size) {
        if (te == null) {
            return TablerIcon.of(OTHER.iconName, size).withColor(OTHER.color());
        }
        ElementKind kind = of(te);
        if (kind == SAMPLER) {
            String method = te.getPropertyAsString(HTTP_METHOD_PROPERTY);
            if (!method.isEmpty()) {
                return new MethodBadgeIcon(method, size);
            }
        }
        String specific = SPECIFIC_ICONS.get(te.getClass().getSimpleName());
        if (specific == null) {
            String gui = te.getPropertyAsString(TestElement.GUI_CLASS);
            specific = SPECIFIC_ICONS.get(gui.substring(gui.lastIndexOf('.') + 1));
        }
        return TablerIcon.of(specific != null ? specific : kind.iconName, size).withColor(kind.color());
    }

    /**
     * An element icon as drawn on a highlighted row: in the color of the row's text when its own color would not
     * stand out, as on the solid accent of the high contrast theme.
     */
    static Icon onSelection(Icon icon, Color background, Color text) {
        if (background == null || text == null) {
            return icon;
        }
        if (icon instanceof TablerIcon tabler && EditorPolish.contrast(tabler.currentColor(), background) < 3) {
            return tabler.withColor(text);
        }
        if (icon instanceof MethodBadgeIcon badge && EditorPolish.contrast(badge.currentColor(), background) < 3) {
            return badge.withColor(text);
        }
        return icon;
    }

    /**
     * Icon of a menu item that adds an element of this family.
     *
     * @param guiClassName class name of the element GUI, for the more specific icons
     * @param size icon size in unscaled pixels
     * @return the icon
     */
    Icon menuIcon(String guiClassName, int size) {
        String simple = guiClassName == null ? "" : guiClassName.substring(guiClassName.lastIndexOf('.') + 1);
        String specific = SPECIFIC_ICONS.get(simple);
        if (specific == null && simple.startsWith("Http")) { // $NON-NLS-1$
            specific = "world"; // $NON-NLS-1$
        }
        return TablerIcon.of(specific != null ? specific : iconName, size).withColor(color());
    }

    /** Color of an HTTP method badge, Postman style. */
    static Color methodColor(String method) {
        return switch (method.toUpperCase(Locale.ROOT)) {
            case "GET" -> ModernColors.palette(ModernColors.GREEN); // $NON-NLS-1$
            case "POST" -> ModernColors.palette(ModernColors.AMBER); // $NON-NLS-1$
            case "PUT" -> ModernColors.palette(ModernColors.BLUE); // $NON-NLS-1$
            case "PATCH" -> ModernColors.palette(ModernColors.VIOLET); // $NON-NLS-1$
            case "DELETE" -> ModernColors.palette(ModernColors.RED); // $NON-NLS-1$
            default -> ModernColors.palette(ModernColors.TEAL);
        };
    }

    /** Short label of an HTTP method badge. */
    static String methodLabel(String method) {
        String m = method.toUpperCase(Locale.ROOT);
        return switch (m) {
            case "DELETE" -> "DEL"; // $NON-NLS-1$ // $NON-NLS-2$
            case "OPTIONS" -> "OPT"; // $NON-NLS-1$ // $NON-NLS-2$
            default -> m.length() > 5 ? m.substring(0, 5) : m;
        };
    }
}
