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
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.Icon;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;

import org.apache.jmeter.gui.action.ActionNames;
import org.apache.jmeter.gui.util.MenuFactory;
import org.apache.jmeter.util.JMeterUtils;

/**
 * Gives the items of every menu an icon, right-click menus included: the Tabler icon of their action, or, in the
 * "Add" menus, the icon and color the explorer uses for that kind of element.
 * <p>
 * Menus are decorated the first time they open, before they are shown, so their size accounts for the icons.
 */
final class MenuDecorator {
    private static final int ICON_SIZE = 16;
    private static final String DECORATED = "modern.menuDecorated"; // $NON-NLS-1$

    private static final Map<String, String> ACTION_ICONS = Map.ofEntries(
            Map.entry(ActionNames.CUT, "cut"), // $NON-NLS-1$
            Map.entry(ActionNames.COPY, "copy"), // $NON-NLS-1$
            Map.entry(ActionNames.PASTE, "clipboard"), // $NON-NLS-1$
            Map.entry(ActionNames.DUPLICATE, "stack-2"), // $NON-NLS-1$
            Map.entry(ActionNames.DUPLICATE_TEST_PLAN, "stack-2"), // $NON-NLS-1$
            Map.entry(ActionNames.REMOVE, "trash"), // $NON-NLS-1$
            Map.entry(ActionNames.OPEN, "folder-open"), // $NON-NLS-1$
            Map.entry(ActionNames.CLOSE, "file-plus"), // $NON-NLS-1$
            Map.entry(ActionNames.TEMPLATES, "template"), // $NON-NLS-1$
            Map.entry(ActionNames.MERGE, "git-branch"), // $NON-NLS-1$
            Map.entry(ActionNames.SAVE, "device-floppy"), // $NON-NLS-1$
            Map.entry(ActionNames.SAVE_AS, "device-floppy"), // $NON-NLS-1$
            Map.entry(ActionNames.SAVE_ALL_AS, "device-floppy"), // $NON-NLS-1$
            Map.entry(ActionNames.SAVE_AS_TEST_FRAGMENT, "puzzle"), // $NON-NLS-1$
            Map.entry(ActionNames.COPY_CODE, "code"), // $NON-NLS-1$
            Map.entry(ActionNames.SAVE_GRAPHICS, "file-upload"), // $NON-NLS-1$
            Map.entry(ActionNames.SAVE_GRAPHICS_ALL, "file-upload"), // $NON-NLS-1$
            Map.entry(ActionNames.ENABLE, "toggle-left"), // $NON-NLS-1$
            Map.entry(ActionNames.DISABLE, "ban"), // $NON-NLS-1$
            Map.entry(ActionNames.TOGGLE, "toggle-left"), // $NON-NLS-1$
            Map.entry(ActionNames.HELP, "help-circle"), // $NON-NLS-1$
            Map.entry(ActionNames.UNDO, "arrow-back-up"), // $NON-NLS-1$
            Map.entry(ActionNames.REDO, "arrow-forward-up"), // $NON-NLS-1$
            Map.entry(ActionNames.ADD_THINK_TIME_BETWEEN_EACH_STEP, "clock"), // $NON-NLS-1$
            Map.entry(ActionNames.APPLY_NAMING_CONVENTION, "sparkles"), // $NON-NLS-1$
            Map.entry(ActionNames.ACTION_START, "player-play"), // $NON-NLS-1$
            Map.entry(ActionNames.RUN_TG, "player-play"), // $NON-NLS-1$
            Map.entry(ActionNames.ACTION_START_NO_TIMERS, "player-track-next"), // $NON-NLS-1$
            Map.entry(ActionNames.RUN_TG_NO_TIMERS, "player-track-next"), // $NON-NLS-1$
            Map.entry(ActionNames.VALIDATE_TG, "checks"), // $NON-NLS-1$
            Map.entry(ActionNames.ACTION_STOP, "player-stop"), // $NON-NLS-1$
            Map.entry(ActionNames.ACTION_SHUTDOWN, "power"), // $NON-NLS-1$
            Map.entry(ActionNames.CLEAR, "eraser"), // $NON-NLS-1$
            Map.entry(ActionNames.CLEAR_ALL, "eraser"), // $NON-NLS-1$
            Map.entry(ActionNames.SEARCH_TREE, "search"), // $NON-NLS-1$
            Map.entry(ActionNames.SEARCH_RESET, "zoom-cancel"), // $NON-NLS-1$
            Map.entry(ActionNames.FUNCTIONS, "math-function"), // $NON-NLS-1$
            Map.entry(ActionNames.COLLAPSE_ALL, "chevrons-up"), // $NON-NLS-1$
            Map.entry(ActionNames.EXPAND_ALL, "chevrons-down"), // $NON-NLS-1$
            Map.entry(ActionNames.HTML_REPORT, "chart-bar"), // $NON-NLS-1$
            Map.entry(ActionNames.SCHEMATIC_VIEW, "list-details"), // $NON-NLS-1$
            Map.entry(ActionNames.PARSE_CURL, "terminal-2"), // $NON-NLS-1$
            Map.entry(ActionNames.COMPILE_JSR223, "code"), // $NON-NLS-1$
            Map.entry(ActionNames.LOGGER_PANEL_ENABLE_DISABLE, "layout-bottombar"), // $NON-NLS-1$
            Map.entry(ActionNames.EXIT, "power") // $NON-NLS-1$
    );

    private static boolean installed;

    /** Submenu label to its icon, and to the element family it adds when it is a category of "Add". */
    private final Map<String, String> menuIcons = new HashMap<>();
    private final Map<String, ElementKind> categories = new HashMap<>();

    private MenuDecorator() {
        category(MenuFactory.THREADS, ElementKind.THREAD_GROUP);
        category(MenuFactory.FRAGMENTS, ElementKind.FRAGMENT);
        category(MenuFactory.CONTROLLERS, ElementKind.CONTROLLER);
        category(MenuFactory.SAMPLERS, ElementKind.SAMPLER);
        category(MenuFactory.CONFIG_ELEMENTS, ElementKind.CONFIG);
        category(MenuFactory.TIMERS, ElementKind.TIMER);
        category(MenuFactory.PRE_PROCESSORS, ElementKind.PRE_PROCESSOR);
        category(MenuFactory.POST_PROCESSORS, ElementKind.POST_PROCESSOR);
        category(MenuFactory.ASSERTIONS, ElementKind.ASSERTION);
        category(MenuFactory.LISTENERS, ElementKind.LISTENER);
        category(MenuFactory.NON_TEST_ELEMENTS, ElementKind.NON_TEST);
        menuIcons.put(JMeterUtils.getResString("add"), "plus"); // $NON-NLS-1$ // $NON-NLS-2$
        menuIcons.put(JMeterUtils.getResString("insert_parent"), "git-branch"); // $NON-NLS-1$ // $NON-NLS-2$
        menuIcons.put(JMeterUtils.getResString("change_parent"), "refresh"); // $NON-NLS-1$ // $NON-NLS-2$
    }

    private void category(String resource, ElementKind kind) {
        categories.put(JMeterUtils.getResString(resource), kind);
    }

    /**
     * Decorates every menu of the application from now on.
     *
     * @param extraItems adds items to a right-click menu before it is decorated
     */
    static synchronized void install(Consumer<JPopupMenu> extraItems) {
        if (installed) {
            return;
        }
        installed = true;
        MenuDecorator decorator = new MenuDecorator();
        MenuSelectionManager.defaultManager().addChangeListener(e -> {
            MenuElement[] path = MenuSelectionManager.defaultManager().getSelectedPath();
            if (path.length > 0 && path[0] instanceof JPopupMenu popup) {
                // a right-click menu: the selection is set before it shows
                if (!Boolean.TRUE.equals(popup.getClientProperty(DECORATED))) {
                    extraItems.accept(popup);
                }
                decorator.decorate(popup, null);
            } else if (path.length > 1 && path[0] instanceof JMenuBar && path[1] instanceof JMenu menu) {
                decorator.decorate(menu.getPopupMenu(), null);
            }
        });
    }

    private void decorate(JPopupMenu popup, ElementKind kind) {
        if (Boolean.TRUE.equals(popup.getClientProperty(DECORATED))) {
            return;
        }
        popup.putClientProperty(DECORATED, true);
        for (Component c : popup.getComponents()) {
            if (c instanceof JMenu menu) {
                ElementKind category = categories.get(menu.getText());
                if (menu.getIcon() == null) {
                    menu.setIcon(menuIcon(menu, category));
                }
                decorate(menu.getPopupMenu(), category);
            } else if (c instanceof JMenuItem item && item.getIcon() == null) {
                item.setIcon(itemIcon(item, kind));
            }
        }
    }

    private Icon menuIcon(JMenu menu, ElementKind category) {
        if (category != null) {
            return category.menuIcon(null, ICON_SIZE);
        }
        String name = menuIcons.get(menu.getText());
        return name == null ? null : TablerIcon.of(name, ICON_SIZE).withColor(ModernColors::muted);
    }

    private static Icon itemIcon(JMenuItem item, ElementKind kind) {
        if (kind != null && ActionNames.ADD.equals(item.getActionCommand())) {
            return kind.menuIcon(item.getName(), ICON_SIZE);
        }
        String name = ACTION_ICONS.get(item.getActionCommand());
        return name == null ? null : TablerIcon.of(name, ICON_SIZE).withColor(ModernColors::muted);
    }
}
