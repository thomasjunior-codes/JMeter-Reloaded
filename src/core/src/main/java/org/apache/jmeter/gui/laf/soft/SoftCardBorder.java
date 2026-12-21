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

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.geom.RoundRectangle2D;

import javax.swing.UIManager;
import javax.swing.border.AbstractBorder;
import javax.swing.plaf.UIResource;

import com.formdev.flatlaf.ui.FlatUIUtils;
import com.formdev.flatlaf.util.UIScale;

/**
 * Border that turns a panel into a raised rounded card. Used as the inner border of titled panels, so the
 * many titled sections of JMeter element screens read as soft cards.
 * <p>
 * When shadows are disabled (high contrast theme) the card gets a solid outline instead.
 */
public class SoftCardBorder extends AbstractBorder implements UIResource {
    private static final long serialVersionUID = 1L;

    private final SoftShadows shadows = SoftShadows.fromUIManager();
    private final int shadowRoom = SoftShadows.getInt("Soft.cardShadowRoom", 6); // $NON-NLS-1$
    private final int padding = SoftShadows.getInt("Soft.cardPadding", 6); // $NON-NLS-1$
    private final int arc = SoftShadows.getInt("Soft.cardArc", 16); // $NON-NLS-1$
    private final int outlineWidth = SoftShadows.getInt("Soft.cardOutlineWidth", 1); // $NON-NLS-1$
    private final Color outlineColor = UIManager.getColor("Soft.cardOutlineColor"); // $NON-NLS-1$

    @Override
    public Insets getBorderInsets(Component c, Insets insets) {
        int size = UIScale.scale(shadowRoom + padding);
        insets.set(size, size, size, size);
        return insets;
    }

    @Override
    public boolean isBorderOpaque() {
        return false;
    }

    @Override
    public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            FlatUIUtils.setRenderingHints(g2);
            float room = UIScale.scale((float) shadowRoom);
            float scaledArc = UIScale.scale((float) arc);
            float fx = x + room;
            float fy = y + room;
            float fw = width - 2 * room;
            float fh = height - 2 * room;
            if (shadows.enabled) {
                shadows.paintRaised(g2, fx, fy, fw, fh, scaledArc, room);
            }
            if (outlineColor != null && outlineWidth > 0) {
                float stroke = UIScale.scale((float) outlineWidth);
                g2.setColor(outlineColor);
                g2.setStroke(new BasicStroke(stroke));
                g2.draw(new RoundRectangle2D.Float(fx + stroke / 2, fy + stroke / 2,
                        fw - stroke, fh - stroke, scaledArc, scaledArc));
            }
        } finally {
            g2.dispose();
        }
    }
}
