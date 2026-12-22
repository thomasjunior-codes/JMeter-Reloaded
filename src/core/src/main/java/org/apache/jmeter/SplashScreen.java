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

package org.apache.jmeter;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;

import javax.imageio.ImageIO;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;

import org.apache.jmeter.util.JMeterUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.formdev.flatlaf.util.UIScale;
import com.github.weisj.darklaf.properties.icons.ThemedSVGIcon;
import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.view.ViewBox;

/**
 * Splash Screen
 * @since 3.2
 */
public class SplashScreen extends JDialog {
    private static final Logger log = LoggerFactory.getLogger(SplashScreen.class);

    private static final long serialVersionUID = 1L;
    private final JProgressBar progressBar = new JProgressBar(0, 100);

    /**
     * Constructor
     */
    public SplashScreen() {
        setLayout(new BorderLayout());
        add(loadLogo(), BorderLayout.CENTER);
        add(progressBar, BorderLayout.SOUTH);
        setModalityType(ModalityType.APPLICATION_MODAL);
        setAutoRequestFocus(true);
        setUndecorated(true);
        pack();
        setLocationRelativeTo(null);
    }

    public static JComponent loadLogo() {
        Icon reloaded = ReloadedLogo.load();
        if (reloaded != null) {
            return new JLabel(reloaded);
        }
        JLabel logo = new JLabel();
        logo.setBorder(new EmptyBorder(10, 10, 10, 10));
        URI svgUri = null;
        String svgResourcePath = "/org/apache/jmeter/images/logo.svg";
        try {
            URL svgUrl = JMeterUtils.class.getResource(svgResourcePath);
            if (svgUrl != null) {
                svgUri = svgUrl.toURI();
            }
        } catch (URISyntaxException e) {
            log.warn("Unable to find logo {}", svgResourcePath, e);
        }

        if (svgUri != null) {
            Icon icon = new ThemedSVGIcon(svgUri, 521, 177);
            logo.setIcon(icon);
        } else {
            // Fallback logo
            logo.setText("<html>" +
                    "<span style=\"font-size:36px;font-family:'Lucida Grande',Corbel,Arial;color:#D11123\">&nbsp;&nbsp;APACHE<br></span>" +
                    "<span style=\"font-size:100px;font-family:'Lucida Grande',Corbel,Arial;font-weight:bold\">" +
                    "<span style=\"color:#D11123\">J</span>Meter" +
                    "<span style=\"color:#4d4d4d\">™</span></span></html>");
        }
        return logo;
    }

    /**
     * The JMeter Reloaded logo, drawn at twice its size so it stays sharp on high resolution screens, with a
     * "made by SUDUMANN" line under its "powered by Apache JMeter" line, in the same type and color.
     */
    private static final class ReloadedLogo implements Icon {
        private static final String RESOURCE = "/org/apache/jmeter/images/jmeter-reloaded-logo.png"; // $NON-NLS-1$
        /** The SUDUMANN wordmark with light letters, for the dark logo. */
        private static final String BRAND = "/org/apache/jmeter/images/sudumann-light.svg"; // $NON-NLS-1$
        /** Height added under the image for the brand line, in unscaled pixels. */
        private static final int BAND = 18;
        /** Where the "powered by Apache JMeter" line of the image starts, in unscaled pixels. */
        private static final int TEXT_X = 186;
        /** Baseline of the brand line, one line under the Apache line of the image, in unscaled pixels. */
        private static final int BASELINE = 198;
        private static final int FONT_SIZE = 15;
        /** Height of the wordmark; its letters fill 10 of the 12 units of its view box. */
        private static final int BRAND_HEIGHT = 13;
        /** The view box of the wordmark: x, y, width, height. */
        private static final float[] BRAND_BOX = {-6, -1, 98, 12};
        private static final Color TEXT = new Color(0x98A1B0);

        private final BufferedImage image;
        private final SVGDocument brand;

        private ReloadedLogo(BufferedImage image, SVGDocument brand) {
            this.image = image;
            this.brand = brand;
        }

        static Icon load() {
            try (InputStream in = SplashScreen.class.getResourceAsStream(RESOURCE)) {
                return in == null ? null : new ReloadedLogo(ImageIO.read(in), loadBrand());
            } catch (IOException e) {
                log.warn("Unable to load logo {}", RESOURCE, e);
                return null;
            }
        }

        private static SVGDocument loadBrand() {
            try (InputStream in = SplashScreen.class.getResourceAsStream(BRAND)) {
                return in == null ? null : new SVGLoader().load(in, null, LoaderContext.createDefault());
            } catch (IOException e) {
                log.warn("Unable to load logo {}", BRAND, e);
                return null;
            }
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                int width = getIconWidth();
                int imageHeight = UIScale.scale(image.getHeight() / 2);
                g2.drawImage(image, x, y, width, imageHeight, null);
                // the band under the image continues its last row
                g2.drawImage(image, x, y + imageHeight, x + width, y + getIconHeight(),
                        0, image.getHeight() - 1, image.getWidth(), image.getHeight(), null);
                paintBrand(c, g2, x, y);
            } finally {
                g2.dispose();
            }
        }

        private void paintBrand(Component c, Graphics2D g2, int x, int y) {
            if (brand == null) {
                return;
            }
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            Font base = UIManager.getFont("Label.font"); // $NON-NLS-1$
            Font font = (base != null ? base : new Font(Font.SANS_SERIF, Font.PLAIN, FONT_SIZE))
                    .deriveFont(Font.PLAIN, UIScale.scale((float) FONT_SIZE));
            g2.setFont(font);
            g2.setColor(TEXT);
            String madeBy = "made by "; // $NON-NLS-1$
            int textX = x + UIScale.scale(TEXT_X);
            int baseline = y + UIScale.scale(BASELINE);
            g2.drawString(madeBy, textX, baseline);

            float height = UIScale.scale((float) BRAND_HEIGHT);
            float width = height * BRAND_BOX[2] / BRAND_BOX[3];
            // after a space: the view box starts with the dash of the wordmark
            float left = textX + (float) g2.getFontMetrics().getStringBounds(madeBy, g2).getWidth();
            // the letters end at 11 of the 12 units of the view box: put them on the baseline
            float top = baseline - height * 11 / 12;
            brand.render(c, g2, new ViewBox(left, top, width, height));
        }

        @Override
        public int getIconWidth() {
            return UIScale.scale(image.getWidth() / 2);
        }

        @Override
        public int getIconHeight() {
            return UIScale.scale(image.getHeight() / 2 + BAND);
        }
    }

    /**
     * Show screen
     */
    public void showScreen() {
        SwingUtilities.invokeLater(() -> setVisible(true));
    }

    /**
     * Close splash
     */
    public void close() {
        SwingUtilities.invokeLater(() -> {
            setVisible(false);
            dispose();
        });
    }

    /**
     * @param progress Loading progress
     */
    public void setProgress(final int progress) {
        if (SwingUtilities.isEventDispatchThread()) {
            progressBar.setValue(progress);
        } else {
            SwingUtilities.invokeLater(() -> progressBar.setValue(progress));
        }
    }
}
