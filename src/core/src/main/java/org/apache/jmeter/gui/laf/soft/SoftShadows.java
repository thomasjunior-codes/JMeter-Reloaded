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

package org.apache.jmeter.gui.laf.soft;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.io.Serializable;

import javax.swing.UIManager;

/**
 * Paints the two soft shadows of neumorphic surfaces: a dark one towards the bottom right and a light one
 * towards the top left, as if lit from the top left.
 * <p>
 * The blur is approximated with a few translucent layers, which is cheap enough for every button and field.
 */
final class SoftShadows implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final int MAX_LAYERS = 6;

    final boolean enabled;
    final Color dark;
    final Color light;

    private SoftShadows(boolean enabled, Color dark, Color light) {
        this.enabled = enabled;
        this.dark = dark;
        this.light = light;
    }

    /**
     * Reads the shadow settings of the current look and feel ({@code Soft.shadowsEnabled},
     * {@code Soft.shadowDarkColor}, {@code Soft.shadowLightColor}).
     */
    static SoftShadows fromUIManager() {
        Color dark = UIManager.getColor("Soft.shadowDarkColor"); // $NON-NLS-1$
        Color light = UIManager.getColor("Soft.shadowLightColor"); // $NON-NLS-1$
        boolean enabled = UIManager.getBoolean("Soft.shadowsEnabled") // $NON-NLS-1$
                && dark != null && light != null;
        return new SoftShadows(enabled, dark, light);
    }

    static int getInt(String key, int defaultValue) {
        Object value = UIManager.get(key);
        return value instanceof Integer number ? number : defaultValue;
    }

    /**
     * Paints shadows outside of the given rounded rectangle, so the surface looks raised.
     * The shadows extend at most {@code room} pixels outside the rectangle.
     */
    void paintRaised(Graphics2D g, float x, float y, float w, float h, float arc, float room) {
        if (!enabled || room < 1 || w <= 0 || h <= 0) {
            return;
        }
        float size = room / 1.5f;
        float offset = size / 2;
        float clampedArc = Math.min(arc, Math.min(w, h));
        Shape face = roundRect(x, y, w, h, clampedArc);
        Area outside = new Area(new Rectangle2D.Float(x - 2 * room, y - 2 * room, w + 4 * room, h + 4 * room));
        outside.subtract(new Area(face));
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.clip(outside);
            int layers = layers(size);
            for (int i = layers; i >= 1; i--) {
                float grow = size * i / layers;
                g2.setColor(layerColor(dark, layers));
                g2.fill(roundRect(x + offset - grow, y + offset - grow,
                        w + 2 * grow, h + 2 * grow, clampedArc + 2 * grow));
                g2.setColor(layerColor(light, layers));
                g2.fill(roundRect(x - offset - grow, y - offset - grow,
                        w + 2 * grow, h + 2 * grow, clampedArc + 2 * grow));
            }
        } finally {
            g2.dispose();
        }
    }

    /**
     * Paints shadows inside the given rounded rectangle, so the surface looks pressed in.
     */
    void paintInset(Graphics2D g, float x, float y, float w, float h, float arc, float size) {
        if (!enabled || size < 1 || w <= 0 || h <= 0) {
            return;
        }
        float clampedArc = Math.min(arc, Math.min(w, h));
        Shape face = roundRect(x, y, w, h, clampedArc);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.clip(face);
            int layers = layers(size);
            Color darkLayer = layerColor(dark, layers);
            Color lightLayer = layerColor(light, layers);
            for (int i = 1; i <= layers; i++) {
                float d = size * i / layers;
                Area darkEdge = new Area(face);
                darkEdge.subtract(new Area(roundRect(x + d, y + d, w, h, clampedArc)));
                g2.setColor(darkLayer);
                g2.fill(darkEdge);
                Area lightEdge = new Area(face);
                lightEdge.subtract(new Area(roundRect(x - d, y - d, w, h, clampedArc)));
                g2.setColor(lightLayer);
                g2.fill(lightEdge);
            }
        } finally {
            g2.dispose();
        }
    }

    private static int layers(float size) {
        return Math.max(2, Math.min(MAX_LAYERS, Math.round(size)));
    }

    private static Color layerColor(Color color, int layers) {
        int alpha = Math.max(1, Math.round(color.getAlpha() / (float) layers));
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    private static Shape roundRect(float x, float y, float w, float h, float arc) {
        return new RoundRectangle2D.Float(x, y, w, h, arc, arc);
    }
}
