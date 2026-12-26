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

import com.formdev.flatlaf.ui.FlatRoundBorder;

/**
 * Combo box and spinner border: a thin line that turns into the accent color, with a soft ring around it, when the field has the focus.
 */
public class SoftRoundBorder extends FlatRoundBorder {
    public SoftRoundBorder() {
        SoftFields.style(this::styleField);
    }

    private void styleField(SoftFields.Style style) {
        borderColor = style.border();
        focusColor = style.focus();
        focusWidth = style.focusWidth();
        innerFocusWidth = 0;
    }
}
