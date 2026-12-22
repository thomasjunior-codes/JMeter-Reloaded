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

package org.apache.jmeter.gui.action;

import java.awt.event.ActionEvent;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import org.apache.jmeter.gui.laf.soft.SoftAccent;
import org.apache.jmeter.gui.laf.soft.SoftThemes;

import com.google.auto.service.AutoService;

/**
 * Implements the Options &gt; Look and Feel &gt; Accent color menu items of the Soft UI themes.
 */
@AutoService(Command.class)
public class SoftAccentCommand extends AbstractAction {
    private static final Set<String> COMMANDS;

    static {
        Set<String> commands = new LinkedHashSet<>();
        for (SoftAccent accent : SoftAccent.values()) {
            commands.add(getCommand(accent));
        }
        COMMANDS = Collections.unmodifiableSet(commands);
    }

    /**
     * @param accent accent color
     * @return the action command that selects the accent
     */
    public static String getCommand(SoftAccent accent) {
        return ActionNames.LAF_ACCENT_PREFIX + accent.getId();
    }

    @Override
    public void doAction(ActionEvent ev) {
        String id = ev.getActionCommand().substring(ActionNames.LAF_ACCENT_PREFIX.length());
        SoftThemes.setAccent(SoftAccent.fromId(id, SoftThemes.DEFAULT_ACCENT));
        if (SoftThemes.isSoftLafActive()) {
            // Reinstall the current theme so it picks up the new accent
            LookAndFeelCommand.activateLookAndFeel(LookAndFeelCommand.getPreferredLafCommand());
        }
    }

    @Override
    public Set<String> getActionNames() {
        return COMMANDS;
    }
}
