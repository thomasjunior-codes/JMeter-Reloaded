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

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.function.Supplier;

import javax.swing.JComponent;

import com.formdev.flatlaf.util.UIScale;

/**
 * Small area chart of the last minute, drawn on a rounded card with a title and the latest value.
 * Missing values ({@code NaN}) break the line.
 */
final class Sparkline extends JComponent {
    private static final long serialVersionUID = 1L;

    private final String title;
    private final transient Supplier<Color> color;
    private double[] values = new double[0];
    private String current = "";

    Sparkline(String title, Supplier<Color> color) {
        this.title = title;
        this.color = color;
        setPreferredSize(new Dimension(UIScale.scale(320), UIScale.scale(130)));
        setMinimumSize(new Dimension(UIScale.scale(160), UIScale.scale(90)));
    }

    void setValues(double[] newValues, String currentText) {
        this.values = newValues.clone();
        this.current = currentText;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int arc = UIScale.scale(14);
            g2.setColor(ModernColors.explorer());
            g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
            g2.setColor(ModernColors.separator());
            g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);

            int pad = UIScale.scale(12);
            Font base = getFont() != null ? getFont() : g2.getFont();
            g2.setFont(base);
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(ModernColors.muted());
            g2.drawString(title, pad, pad + fm.getAscent());
            Font big = base.deriveFont(Font.BOLD, base.getSize2D() * 1.15f);
            g2.setFont(big);
            FontMetrics bfm = g2.getFontMetrics();
            g2.setColor(ModernColors.foreground());
            g2.drawString(current, w - pad - bfm.stringWidth(current), pad + fm.getAscent());

            int top = pad + fm.getHeight() + UIScale.scale(8);
            int bottom = h - pad;
            int left = pad;
            int right = w - pad;
            g2.setColor(ModernColors.separator());
            g2.fillRect(left, bottom, right - left, 1);
            if (values.length < 2 || bottom - top < 4) {
                return;
            }
            double max = 0;
            for (double v : values) {
                if (!Double.isNaN(v)) {
                    max = Math.max(max, v);
                }
            }
            if (max <= 0) {
                return;
            }
            max *= 1.15;
            double step = (right - left) / (double) (values.length - 1);
            Color c = color.get();
            Path2D line = new Path2D.Double();
            Path2D area = new Path2D.Double();
            boolean drawing = false;
            double segmentStart = left;
            double lastX = left;
            for (int i = 0; i < values.length; i++) {
                double x = left + i * step;
                if (Double.isNaN(values[i])) {
                    if (drawing) {
                        area.lineTo(lastX, bottom);
                        area.lineTo(segmentStart, bottom);
                        area.closePath();
                    }
                    drawing = false;
                    continue;
                }
                double y = bottom - (values[i] / max) * (bottom - top);
                if (drawing) {
                    line.lineTo(x, y);
                    area.lineTo(x, y);
                } else {
                    line.moveTo(x, y);
                    area.moveTo(x, bottom);
                    area.lineTo(x, y);
                    segmentStart = x;
                    drawing = true;
                }
                lastX = x;
            }
            if (drawing) {
                area.lineTo(lastX, bottom);
                area.lineTo(segmentStart, bottom);
                area.closePath();
            }
            g2.setPaint(new GradientPaint(0, top, ModernColors.withAlpha(c, 90), 0, bottom,
                    ModernColors.withAlpha(c, 0)));
            g2.fill(area);
            g2.setColor(c);
            g2.setStroke(new BasicStroke(UIScale.scale(1.75f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(line);
        } finally {
            g2.dispose();
        }
    }
}
