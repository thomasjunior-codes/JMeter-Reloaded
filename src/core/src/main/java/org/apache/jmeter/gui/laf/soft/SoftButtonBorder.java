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

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;

import javax.swing.AbstractButton;
import javax.swing.ButtonModel;
import javax.swing.JComponent;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatButtonBorder;
import com.formdev.flatlaf.ui.FlatUIUtils;
import com.formdev.flatlaf.util.UIScale;

/**
 * Button border that makes buttons look raised, and pressed in while they are pressed or selected.
 * <p>
 * Regular buttons reserve {@code Soft.buttonShadowRoom} pixels around them for the shadows (FlatLaf paints the
 * focus ring in the same space). Toolbar buttons use the toolbar spacing insets instead: they stay flat, rise
 * under the mouse and press in while pressed or selected, so a row of toolbar icons does not look busy.
 */
public class SoftButtonBorder extends FlatButtonBorder {
    private final SoftShadows shadows = SoftShadows.fromUIManager();
    private final int shadowRoom = SoftShadows.getInt("Soft.buttonShadowRoom", 4); // $NON-NLS-1$
    private final int insetSize = SoftShadows.getInt("Soft.insetShadowWidth", 4); // $NON-NLS-1$

    @Override
    protected int getFocusWidth(Component c) {
        int focusWidth = super.getFocusWidth(c);
        return paintsRegularShadow(c) ? Math.max(focusWidth, shadowRoom) : focusWidth;
    }

    @Override
    public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
        if (shadows.enabled && c.isEnabled()) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                FlatUIUtils.setRenderingHints(g2);
                if (isToolBar(c)) {
                    paintToolBarShadow(c, g2, x, y, width, height);
                } else if (paintsRegularShadow(c)) {
                    float room = UIScale.scale((float) getFocusWidth(c));
                    float arc = UIScale.scale((float) getArc(c));
                    float fx = x + room;
                    float fy = y + room;
                    float fw = width - 2 * room;
                    float fh = height - 2 * room;
                    if (isDown(c)) {
                        shadows.paintInset(g2, fx, fy, fw, fh, arc, UIScale.scale((float) insetSize));
                    } else {
                        shadows.paintRaised(g2, fx, fy, fw, fh, arc, room);
                    }
                }
            } finally {
                g2.dispose();
            }
        }
        super.paintBorder(c, g, x, y, width, height);
    }

    private void paintToolBarShadow(Component c, Graphics2D g2, int x, int y, int width, int height) {
        Insets spacing = UIScale.scale(toolbarSpacingInsets);
        float room = Math.min(Math.min(spacing.left, spacing.right), Math.min(spacing.top, spacing.bottom));
        float arc = UIScale.scale((float) getArc(c));
        float fx = x + spacing.left;
        float fy = y + spacing.top;
        float fw = width - spacing.left - spacing.right;
        float fh = height - spacing.top - spacing.bottom;
        if (isDown(c)) {
            shadows.paintInset(g2, fx, fy, fw, fh, arc, UIScale.scale((float) insetSize));
        } else if (isRollover(c)) {
            shadows.paintRaised(g2, fx, fy, fw, fh, arc, room);
        }
    }

    private static boolean isRollover(Component c) {
        return c instanceof AbstractButton button && button.getModel().isRollover();
    }

    private boolean paintsRegularShadow(Component c) {
        if (!shadows.enabled || isCellEditor(c) || isToolBar(c) || !(c instanceof AbstractButton button)) {
            return false;
        }
        String type = buttonType(button);
        return button.isContentAreaFilled()
                && !FlatClientProperties.BUTTON_TYPE_BORDERLESS.equals(type)
                && !FlatClientProperties.BUTTON_TYPE_HELP.equals(type)
                && !FlatClientProperties.BUTTON_TYPE_TAB.equals(type);
    }

    private static boolean isToolBar(Component c) {
        return c.getParent() instanceof JToolBar
                || (c instanceof AbstractButton button
                    && FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON.equals(buttonType(button)));
    }

    private static String buttonType(JComponent c) {
        Object value = c.getClientProperty(FlatClientProperties.BUTTON_TYPE);
        return value instanceof String type ? type : null;
    }

    private static boolean isDown(Component c) {
        if (!(c instanceof AbstractButton button)) {
            return false;
        }
        ButtonModel model = button.getModel();
        return (model.isArmed() && model.isPressed())
                || (button instanceof JToggleButton && button.isSelected());
    }
}
