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

import java.awt.Component;
import java.awt.Font;

import javax.swing.Icon;
import javax.swing.JTree;
import javax.swing.tree.DefaultTreeCellRenderer;

import org.apache.jmeter.gui.tree.JMeterTreeNode;
import org.apache.jorphan.util.StringUtilities;

import com.formdev.flatlaf.util.UIScale;

/**
 * Explorer row: element icon or HTTP method badge, then the element name. Disabled elements are dimmed;
 * search and filter matches are bold.
 */
final class ExplorerCellRenderer extends DefaultTreeCellRenderer {
    private static final long serialVersionUID = 1L;
    static final int ICON_SIZE = 16;

    private final transient ExplorerFilter filter;

    ExplorerCellRenderer(ExplorerFilter filter) {
        this.filter = filter;
    }

    @Override
    public Component getTreeCellRendererComponent(JTree tree, Object value, boolean sel, boolean expanded,
            boolean leaf, int row, boolean hasFocus) {
        if (!(value instanceof JMeterTreeNode node)) {
            return super.getTreeCellRendererComponent(tree, value, sel, expanded, leaf, row, hasFocus);
        }
        String name = node.getName();
        super.getTreeCellRendererComponent(tree, StringUtilities.isBlank(name) ? " " : name, // $NON-NLS-1$
                sel, expanded, leaf, row, false);
        boolean enabled = node.isEnabled();
        Icon icon = ElementKind.iconFor(node.getTestElement(), ICON_SIZE);
        if (!enabled) {
            if (icon instanceof TablerIcon tabler) {
                icon = tabler.disabled();
            } else if (icon instanceof MethodBadgeIcon badge) {
                icon = badge.asDisabled();
            }
        }
        if (sel) {
            icon = ElementKind.onSelection(icon, ExplorerHoverUI.selectionColor(tree), ExplorerHoverUI.selectionText(tree));
        }
        setIcon(icon);
        setDisabledIcon(icon);
        setEnabled(enabled);
        setIconTextGap(UIScale.scale(6));
        setBorder(null);

        boolean match = filter.isActive() && filter.matches(node);
        boolean marked = node.isMarkedBySearch();
        Font font = tree.getFont();
        setFont(match || marked ? font.deriveFont(Font.BOLD) : font);
        if (!sel) {
            if (marked) {
                setForeground(ModernColors.accent());
            } else if (filter.isActive() && !match && !filter.leadsToMatch(node)) {
                setForeground(ModernColors.mix(ModernColors.muted(), ModernColors.explorer(), 0.75f));
            }
        }
        return this;
    }
}
