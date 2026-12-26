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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.util.Collections;

import javax.swing.ButtonGroup;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

class EditorPolishTest {
    private static final Color DARK = new Color(38, 43, 52);

    private static ButtonGroup addRadios(JPanel panel, String... names) {
        ButtonGroup group = new ButtonGroup();
        for (String name : names) {
            JRadioButton radio = new JRadioButton(name);
            group.add(radio);
            panel.add(radio);
        }
        return group;
    }

    private static int count(Container panel, Class<? extends Component> type) {
        int count = 0;
        for (Component child : panel.getComponents()) {
            if (type.isInstance(child)) {
                count++;
            }
        }
        return count;
    }

    @Test
    void rebuiltRadioButtonsGetOneNewList() throws Exception {
        JPanel panel = new JPanel();
        SwingUtilities.invokeAndWait(() -> {
            ButtonGroup group = addRadios(panel, "text", "file", "folder");
            EditorPolish.radiosToDropdowns(panel);
            // what JLabeledRadio.resetButtons does: the old buttons leave their group, new ones are added
            for (var button : Collections.list(group.getElements())) {
                group.remove(button);
            }
            addRadios(panel, "text", "file", "folder");
        });
        // the new buttons are replaced after the editor has finished adding them
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(1, count(panel, JComboBox.class), "drop-down lists");
            assertEquals(0, count(panel, JRadioButton.class), "radio buttons");
        });
    }

    @Test
    void darkTextIsLightenedOnADarkBackground() {
        for (Color color : new Color[] {Color.BLACK, Color.BLUE, new Color(128, 0, 128)}) {
            assertTrue(EditorPolish.contrast(EditorPolish.readable(color, DARK), DARK) >= 4.5, color.toString());
        }
    }

    @Test
    void readableTextKeepsItsColor() {
        assertEquals(Color.RED, EditorPolish.readable(Color.RED, DARK));
        assertEquals(Color.BLUE, EditorPolish.readable(Color.BLUE, Color.WHITE));
    }
}
