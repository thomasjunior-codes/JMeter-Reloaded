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
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.util.Map;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;

import org.apache.jmeter.gui.action.ActionNames;
import org.apache.jmeter.gui.util.JMeterToolBar;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

/**
 * Turns JMeter's main toolbar into a vertical rail on the left of the window, with Tabler icons.
 * The toolbar keeps its buttons and actions, so enabling and disabling them during runs works as before.
 */
final class ToolRail {
    private static final int ICON_SIZE = 20;

    /** Icon of each toolbar action, and its color family. */
    private static final Map<String, String[]> ICONS = Map.ofEntries(
            Map.entry(ActionNames.CLOSE, new String[]{"file-plus", null}), // $NON-NLS-1$
            Map.entry(ActionNames.TEMPLATES, new String[]{"template", null}), // $NON-NLS-1$
            Map.entry(ActionNames.OPEN, new String[]{"folder-open", null}), // $NON-NLS-1$
            Map.entry(ActionNames.SAVE, new String[]{"device-floppy", null}), // $NON-NLS-1$
            Map.entry(ActionNames.SAVE_AS, new String[]{"device-floppy", null}), // $NON-NLS-1$
            Map.entry(ActionNames.UNDO, new String[]{"arrow-back-up", null}), // $NON-NLS-1$
            Map.entry(ActionNames.REDO, new String[]{"arrow-forward-up", null}), // $NON-NLS-1$
            Map.entry(ActionNames.CUT, new String[]{"cut", null}), // $NON-NLS-1$
            Map.entry(ActionNames.COPY, new String[]{"copy", null}), // $NON-NLS-1$
            Map.entry(ActionNames.PASTE, new String[]{"clipboard", null}), // $NON-NLS-1$
            Map.entry(ActionNames.EXPAND_ALL, new String[]{"chevrons-down", null}), // $NON-NLS-1$
            Map.entry(ActionNames.COLLAPSE_ALL, new String[]{"chevrons-up", null}), // $NON-NLS-1$
            Map.entry(ActionNames.TOGGLE, new String[]{"toggle-left", null}), // $NON-NLS-1$
            Map.entry(ActionNames.ACTION_START, new String[]{"player-play", ModernColors.GREEN}), // $NON-NLS-1$
            Map.entry(ActionNames.ACTION_START_NO_TIMERS, new String[]{"player-track-next", ModernColors.GREEN}), // $NON-NLS-1$
            Map.entry(ActionNames.ACTION_STOP, new String[]{"player-stop", ModernColors.RED}), // $NON-NLS-1$
            Map.entry(ActionNames.ACTION_SHUTDOWN, new String[]{"power", ModernColors.RED}), // $NON-NLS-1$
            Map.entry(ActionNames.REMOTE_START_ALL, new String[]{"player-play", ModernColors.GREEN}), // $NON-NLS-1$
            Map.entry(ActionNames.REMOTE_STOP_ALL, new String[]{"player-stop", ModernColors.RED}), // $NON-NLS-1$
            Map.entry(ActionNames.REMOTE_SHUT_ALL, new String[]{"power", ModernColors.RED}), // $NON-NLS-1$
            Map.entry(ActionNames.CLEAR, new String[]{"eraser", null}), // $NON-NLS-1$
            Map.entry(ActionNames.CLEAR_ALL, new String[]{"trash", null}), // $NON-NLS-1$
            Map.entry(ActionNames.SEARCH_TREE, new String[]{"search", null}), // $NON-NLS-1$
            Map.entry(ActionNames.SEARCH_RESET, new String[]{"zoom-cancel", null}), // $NON-NLS-1$
            Map.entry(ActionNames.FUNCTIONS, new String[]{"math-function", null}), // $NON-NLS-1$
            Map.entry(ActionNames.HELP, new String[]{"help-circle", null}) // $NON-NLS-1$
    );

    private ToolRail() {
    }

    /**
     * Restyles the toolbar and wraps it in the rail panel.
     *
     * @param toolBar JMeter's main toolbar
     * @return the rail, to place on the left of the window
     */
    static JComponent install(JMeterToolBar toolBar) {
        toolBar.setOrientation(SwingConstants.VERTICAL);
        toolBar.setFloatable(false);
        toolBar.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        toolBar.setOpaque(false);
        for (Component c : toolBar.getComponents()) {
            restyle(c);
        }
        // the toolbar rebuilds its buttons when the language changes
        toolBar.addContainerListener(new ContainerAdapter() {
            @Override
            public void componentAdded(ContainerEvent e) {
                restyle(e.getChild());
            }
        });

        Surface rail = new Surface(new BorderLayout(), ModernColors::chrome).withLines(Surface.RIGHT);
        JScrollPane scroll = new JScrollPane(toolBar, ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.addMouseWheelListener(e -> {
            java.awt.Rectangle view = scroll.getViewport().getViewRect();
            int dy = e.getWheelRotation() * UIScale.scale(40);
            int max = Math.max(0, toolBar.getHeight() - view.height);
            scroll.getViewport().setViewPosition(new java.awt.Point(0, Math.max(0, Math.min(max, view.y + dy))));
        });
        rail.add(scroll, BorderLayout.CENTER);
        return rail;
    }

    private static void restyle(Component c) {
        if (!(c instanceof JButton button)) {
            return;
        }
        String[] spec = ICONS.get(button.getActionCommand());
        if (spec != null) {
            String colorKey = spec[1];
            Supplier<Color> color = colorKey == null ? ModernColors::foreground : () -> ModernColors.palette(colorKey);
            TablerIcon icon = TablerIcon.of(spec[0], ICON_SIZE).withColor(color);
            button.setIcon(icon);
            button.setPressedIcon(null);
            button.setRolloverIcon(null);
            button.setDisabledIcon(icon.disabled());
        }
        button.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        button.setMargin(new Insets(7, 7, 7, 7));
        Dimension size = new Dimension(UIScale.scale(40), UIScale.scale(40));
        button.setPreferredSize(size);
        button.setMaximumSize(size);
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
    }
}
