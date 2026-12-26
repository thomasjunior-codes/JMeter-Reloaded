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
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import javax.swing.Icon;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.UIManager;

import org.apiguardian.api.API;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.formdev.flatlaf.util.UIScale;
import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.view.ViewBox;

/**
 * An icon from the bundled <a href="https://tabler.io/icons">Tabler Icons</a> set (MIT license).
 * <p>
 * The icons are outline drawings that use {@code currentColor}; this class paints them in a color resolved at
 * paint time, so they follow theme and accent changes without being recreated.
 */
@API(since = "6.0", status = API.Status.EXPERIMENTAL)
public final class TablerIcon implements Icon {
    private static final Logger log = LoggerFactory.getLogger(TablerIcon.class);
    private static final String PATH = "/org/apache/jmeter/images/tabler/"; // $NON-NLS-1$
    private static final Map<String, Optional<String>> SOURCES = new ConcurrentHashMap<>();
    private static final Map<String, Optional<SVGDocument>> DOCUMENTS = new ConcurrentHashMap<>();

    private final String name;
    private final int size;
    private final float strokeWidth;
    private final Supplier<Color> color;

    private TablerIcon(String name, int size, float strokeWidth, Supplier<Color> color) {
        this.name = name;
        this.size = size;
        this.strokeWidth = strokeWidth;
        this.color = color;
    }

    /**
     * Creates an icon painted in the label foreground color.
     *
     * @param name Tabler icon name, for example {@code player-play}
     * @param size size in unscaled pixels
     * @return the icon
     */
    public static TablerIcon of(String name, int size) {
        return new TablerIcon(name, size, size <= 16 ? 1.75f : 1.6f, ModernColors::foreground);
    }

    /**
     * Returns the same drawing in another color.
     *
     * @param newColor supplier evaluated at every paint
     * @return a new icon
     */
    public TablerIcon withColor(Supplier<Color> newColor) {
        return new TablerIcon(name, size, strokeWidth, newColor);
    }

    /**
     * Returns the same drawing in a fixed color.
     *
     * @param newColor the color
     * @return a new icon
     */
    public TablerIcon withColor(Color newColor) {
        return withColor(() -> newColor);
    }

    /**
     * Returns the same drawing with another stroke width.
     *
     * @param width stroke width in the 24 unit icon grid
     * @return a new icon
     */
    public TablerIcon withStroke(float width) {
        return new TablerIcon(name, size, width, color);
    }

    /**
     * Returns the icon to show on a disabled component.
     *
     * @return a new icon in the disabled text color
     */
    public TablerIcon disabled() {
        return withColor(() -> ModernColors.mix(ModernColors.muted(), ModernColors.panel(), 0.7f));
    }

    /** The color the icon is drawn in now. */
    Color currentColor() {
        Color c = color.get();
        return c != null ? c : ModernColors.foreground();
    }

    public String getName() {
        return name;
    }

    /** On a highlighted menu item, an icon whose color would not stand out takes the color of the item's text. */
    private static Color readableOnMenu(Component c, Color own) {
        if (c instanceof JMenuItem item && item.isEnabled()
                && (item.getModel().isArmed() || item instanceof JMenu && item.isSelected())) {
            Color background = UIManager.getColor("MenuItem.selectionBackground"); // $NON-NLS-1$
            Color text = UIManager.getColor("MenuItem.selectionForeground"); // $NON-NLS-1$
            if (background != null && text != null && EditorPolish.contrast(own, background) < 3) {
                return text;
            }
        }
        return own;
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Color col = readableOnMenu(c, currentColor());
        Optional<SVGDocument> document = document(col);
        if (document.isEmpty()) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int s = getIconWidth();
            document.get().render(c, g2, new ViewBox(x, y, s, s));
        } finally {
            g2.dispose();
        }
    }

    @Override
    public int getIconWidth() {
        return UIScale.scale(size);
    }

    @Override
    public int getIconHeight() {
        return UIScale.scale(size);
    }

    private Optional<SVGDocument> document(Color col) {
        String key = name + '#' + Integer.toHexString(col.getRGB()) + '#' + strokeWidth;
        return DOCUMENTS.computeIfAbsent(key, k -> source(name).map(svg -> parse(svg, col)));
    }

    private SVGDocument parse(String svg, Color col) {
        String hex = String.format(Locale.ROOT, "#%02x%02x%02x", col.getRed(), col.getGreen(), col.getBlue()); // $NON-NLS-1$
        String text = svg.replace("currentColor", hex) // $NON-NLS-1$
                .replace("stroke-width=\"2\"", "stroke-width=\"" + strokeWidth + "\""); // $NON-NLS-1$ // $NON-NLS-2$
        if (col.getAlpha() < 255) {
            text = text.replace("<svg", "<svg opacity=\"" + col.getAlpha() / 255f + "\""); // $NON-NLS-1$ // $NON-NLS-2$
        }
        SVGDocument doc = new SVGLoader().load(
                new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), null, LoaderContext.createDefault());
        if (doc == null) {
            log.warn("Could not parse icon {}", name);
        }
        return doc;
    }

    private static Optional<String> source(String name) {
        return SOURCES.computeIfAbsent(name, n -> {
            try (InputStream in = TablerIcon.class.getResourceAsStream(PATH + n + ".svg")) { // $NON-NLS-1$
                if (in == null) {
                    log.warn("Icon not found: {}", n);
                    return Optional.empty();
                }
                return Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                log.warn("Could not read icon {}", n, e);
                return Optional.empty();
            }
        });
    }
}
