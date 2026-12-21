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
import java.awt.Graphics;
import java.awt.LayoutManager;
import java.beans.PropertyChangeListener;
import java.util.function.Supplier;

import javax.swing.JPanel;
import javax.swing.UIManager;

import com.formdev.flatlaf.util.UIScale;

/**
 * Panel whose background color is resolved at paint time, so it follows theme switches, and which can draw
 * 1 pixel separator lines on any of its sides.
 */
class Surface extends JPanel {
    private static final long serialVersionUID = 1L;

    static final int TOP = 1;
    static final int LEFT = 2;
    static final int BOTTOM = 4;
    static final int RIGHT = 8;

    private final transient Supplier<Color> background;
    private int lines;

    Surface(LayoutManager layout, Supplier<Color> background) {
        super(layout);
        this.background = background;
    }

    Surface withLines(int sides) {
        this.lines = sides;
        return this;
    }

    @Override
    public Color getBackground() {
        return background != null ? background.get() : super.getBackground();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (lines == 0) {
            return;
        }
        g.setColor(ModernColors.separator());
        int t = Math.max(1, UIScale.scale(1));
        int w = getWidth();
        int h = getHeight();
        if ((lines & TOP) != 0) {
            g.fillRect(0, 0, w, t);
        }
        if ((lines & BOTTOM) != 0) {
            g.fillRect(0, h - t, w, t);
        }
        if ((lines & LEFT) != 0) {
            g.fillRect(0, 0, t, h);
        }
        if ((lines & RIGHT) != 0) {
            g.fillRect(w - t, 0, t, h);
        }
    }

    /**
     * Runs {@code action} now and after every look and feel change, once the new UI defaults are installed.
     *
     * @param action code that applies theme colors to components which keep explicit colors
     */
    static void onThemeChange(Runnable action) {
        action.run();
        PropertyChangeListener listener = evt -> {
            if ("lookAndFeel".equals(evt.getPropertyName())) { // $NON-NLS-1$
                action.run();
            }
        };
        UIManager.addPropertyChangeListener(listener);
    }
}
