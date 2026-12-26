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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.apache.jmeter.config.Argument;
import org.apache.jmeter.gui.util.PowerTableModel;
import org.apache.jorphan.gui.ObjectTableModel;
import org.apache.jorphan.reflect.Functor;
import org.junit.jupiter.api.Test;

class TableRowsTest {
    @Test
    void rowsMoveTogetherToTheGap() {
        assertArrayEquals(new int[] {1, 2, 0, 3}, TableRows.moved(4, new int[] {0}, 3));
        assertArrayEquals(new int[] {3, 0, 1, 2}, TableRows.moved(4, new int[] {3}, 0));
        assertArrayEquals(new int[] {1, 3, 0, 2}, TableRows.moved(4, new int[] {0, 2}, 4));
        assertArrayEquals(new int[] {0, 1, 3, 2, 4}, TableRows.moved(5, new int[] {1, 3}, 2));
    }

    @Test
    void droppingRowsWhereTheyAreChangesNothing() {
        assertTrue(TableRows.isUnchanged(TableRows.moved(4, new int[] {1, 2}, 1)));
        assertTrue(TableRows.isUnchanged(TableRows.moved(4, new int[] {1, 2}, 2)));
        assertTrue(TableRows.isUnchanged(TableRows.moved(4, new int[] {1, 2}, 3)));
    }

    @Test
    void objectsKeepTheirIdentity() {
        ObjectTableModel model = new ObjectTableModel(new String[] {"name"}, Argument.class,
                new Functor[] {new Functor("getName")}, new Functor[] {new Functor("setName")}, new Class<?>[] {String.class});
        Argument a = new Argument("a", "1");
        Argument b = new Argument("b", "2");
        model.addRow(a);
        model.addRow(b);
        TableRows.reorder(model, new int[] {1, 0});
        assertSame(b, model.getObjectListAsList().get(0));
        assertSame(a, model.getObjectListAsList().get(1));
    }

    @Test
    void valuesMoveInOtherModels() {
        PowerTableModel model = new PowerTableModel(new String[] {"name", "value"}, new Class<?>[] {String.class, String.class});
        model.addRow(new Object[] {"a", "1"});
        model.addRow(new Object[] {"b", "2"});
        model.addRow(new Object[] {"c", "3"});
        TableRows.reorder(model, new int[] {2, 0, 1});
        assertArrayEquals(new Object[] {"c", "3"}, model.getRowData(0));
        assertArrayEquals(new Object[] {"a", "1"}, model.getRowData(1));
        assertArrayEquals(new Object[] {"b", "2"}, model.getRowData(2));
    }

    @Test
    void copiedTextStartsWithNameAndValue() {
        List<String> columns = List.of("enable", "name", "value", "encode?", "content_type", "include_equals");
        Object[][] rows = {
                {true, "size", "5000", false, "text/plain", true},
                {false, "note", "two\nlines", true, "text/html", false}};
        assertEquals("size\t5000\tfalse\ttrue\ttext/plain\nnote\ttwo lines\ttrue\tfalse\ttext/html",
                TableRows.text(columns, rows, "\t", column -> false));
    }

    @Test
    void secretsAreNotReadableInCopiedText() {
        assertEquals("user\t********", TableRows.text(List.of("user", "password"),
                new Object[][] {{"user", "hunter2"}}, "\t", column -> column == 1));
    }
}
