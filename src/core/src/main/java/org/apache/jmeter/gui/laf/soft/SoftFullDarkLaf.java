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

import org.apiguardian.api.API;

/**
 * Soft UI theme: near-black surfaces, for dark rooms and OLED screens.
 * It builds on {@link SoftDarkLaf}; its colors are in {@code SoftFullDarkLaf.properties}.
 */
@API(since = "6.0", status = API.Status.EXPERIMENTAL)
public class SoftFullDarkLaf extends SoftDarkLaf {
    private static final long serialVersionUID = 1L;

    public static final String NAME = "Full Dark"; // $NON-NLS-1$

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getDescription() {
        return "JMeter Soft UI Full Dark theme"; // $NON-NLS-1$
    }
}
