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

import java.util.Properties;

import javax.swing.UIDefaults;

import org.apiguardian.api.API;

import com.formdev.flatlaf.FlatDarkLaf;

/**
 * Soft UI high contrast theme: the same shapes as the other Soft UI themes, with solid outlines instead of
 * soft shadows, white text on near-black and a bright accent. Colors are defined in
 * {@code SoftHighContrastLaf.properties}.
 */
@API(since = "6.0", status = API.Status.EXPERIMENTAL)
public class SoftHighContrastLaf extends FlatDarkLaf {
    private static final long serialVersionUID = 1L;

    public static final String NAME = "Soft High Contrast"; // $NON-NLS-1$

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getDescription() {
        return "JMeter Soft UI high contrast theme"; // $NON-NLS-1$
    }

    @Override
    protected Properties getAdditionalDefaults() {
        return SoftLafSupport.additionalDefaults(SoftLafSupport.Variant.HIGH_CONTRAST,
                super.getAdditionalDefaults());
    }

    @Override
    public UIDefaults getDefaults() {
        UIDefaults defaults = super.getDefaults();
        SoftLafSupport.installDefaults(defaults);
        return defaults;
    }
}
