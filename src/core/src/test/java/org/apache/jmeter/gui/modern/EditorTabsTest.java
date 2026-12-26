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

import org.junit.jupiter.api.Test;

class EditorTabsTest {
    private static final int[] OTHERS = {100, 60, 200};

    @Test
    void draggedTabTakesTheNearestPlace() {
        assertEquals(0, EditorTabs.dropIndex(OTHERS, 0));
        assertEquals(0, EditorTabs.dropIndex(OTHERS, 50));
        assertEquals(1, EditorTabs.dropIndex(OTHERS, 51));
        assertEquals(1, EditorTabs.dropIndex(OTHERS, 130));
        assertEquals(2, EditorTabs.dropIndex(OTHERS, 131));
        assertEquals(3, EditorTabs.dropIndex(OTHERS, 360));
    }

    @Test
    void onlyTabStaysFirst() {
        assertEquals(0, EditorTabs.dropIndex(new int[0], 40));
    }
}
