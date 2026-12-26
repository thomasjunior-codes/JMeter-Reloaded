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

package org.apache.jmeter.protocol.http.config.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.apache.jmeter.junit.JMeterTestCase;
import org.junit.jupiter.api.Test;

class MethodChoiceTest extends JMeterTestCase {
    private final MethodChoice choice = new MethodChoice("Method", new String[] {"GET", "POST"});

    @Test
    void customMethodsOfPlansAreKept() {
        choice.setText("${method}");
        assertEquals("${method}", choice.getText());
        choice.setText("PURGE");
        assertEquals("PURGE", choice.getText());
        // the first custom method made room for the second one; the last entry asks for another
        assertEquals(List.of("GET", "POST", "PURGE"), List.of(choice.getItems()).subList(0, 3));
        assertEquals(4, choice.getItems().length);
        choice.setText("POST");
        assertEquals("POST", choice.getText());
    }

    @Test
    void emptyMethodStaysEmpty() {
        choice.setText("POST");
        choice.setText("");
        assertEquals("", choice.getText());
    }

    @Test
    void entryThatAsksIsNotAMethod() {
        choice.setText("POST");
        choice.setSelectedIndex(2);
        assertEquals("POST", choice.getText());
    }
}
