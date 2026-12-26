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

import java.util.List;

import org.apache.jmeter.gui.modern.ExplorerAnimation.Block;
import org.apache.jmeter.gui.modern.ExplorerAnimation.Change;
import org.junit.jupiter.api.Test;

class ExplorerAnimationTest {
    @Test
    void expandingAddsABlockUnderTheParent() {
        assertEquals(
                List.of(new Block(Change.KEPT, 0, 0, 2), new Block(Change.ADDED, 2, 2, 2), new Block(Change.KEPT, 2, 4, 1)),
                ExplorerAnimation.compare(List.of("plan", "group", "report"),
                        List.of("plan", "group", "get", "post", "report")));
    }

    @Test
    void collapsingRemovesABlock() {
        assertEquals(
                List.of(new Block(Change.KEPT, 0, 0, 2), new Block(Change.REMOVED, 2, 2, 2), new Block(Change.KEPT, 4, 2, 1)),
                ExplorerAnimation.compare(List.of("plan", "group", "get", "post", "report"),
                        List.of("plan", "group", "report")));
    }

    @Test
    void expandingAllAddsSeveralBlocks() {
        assertEquals(
                List.of(new Block(Change.KEPT, 0, 0, 2), new Block(Change.ADDED, 2, 2, 1),
                        new Block(Change.KEPT, 2, 3, 1), new Block(Change.ADDED, 3, 4, 1)),
                ExplorerAnimation.compare(List.of("plan", "a", "b"), List.of("plan", "a", "a1", "b", "b1")));
    }

    @Test
    void sameRowsAreOneBlock() {
        assertEquals(List.of(new Block(Change.KEPT, 0, 0, 2)),
                ExplorerAnimation.compare(List.of("a", "b"), List.of("a", "b")));
    }

    @Test
    void aNewOrderIsNotAnimated() {
        assertEquals(List.of(), ExplorerAnimation.compare(List.of("a", "b"), List.of("b", "a")));
    }
}
