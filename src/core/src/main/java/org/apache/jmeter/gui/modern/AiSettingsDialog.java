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

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.net.URI;
import java.text.MessageFormat;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRootPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import org.apache.jmeter.util.JMeterUtils;

import com.formdev.flatlaf.FlatClientProperties;

/** Where the user picks the AI provider and model and enters the API key. */
final class AiSettingsDialog extends JDialog {
    private static final long serialVersionUID = 1L;

    private final JComboBox<AiProvider> providers = new JComboBox<>(AiProvider.values());
    private final JPasswordField key = new JPasswordField(28);
    private final JCheckBox remember = new JCheckBox(text("modern_ai_remember_key")); // $NON-NLS-1$
    private final JTextField url = new JTextField(28);
    private final JComboBox<String> model = new JComboBox<>();
    private final JButton loadModels = new JButton(text("modern_ai_load_models")); // $NON-NLS-1$
    private final JLabel keyHint = new JLabel();
    private final JLabel keyLink = new JLabel();
    private final JLabel status = new JLabel(" "); // $NON-NLS-1$
    /** What the user typed for each provider, kept while they switch between them. */
    private final transient Map<AiProvider, String[]> edits = new EnumMap<>(AiProvider.class);
    private AiProvider shown;
    private boolean saved;

    private AiSettingsDialog(Window owner) {
        super(owner, text("modern_ai_settings_title"), ModalityType.APPLICATION_MODAL); // $NON-NLS-1$
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        model.setEditable(true);
        key.putClientProperty(FlatClientProperties.STYLE, "showRevealButton: true"); // $NON-NLS-1$
        keyHint.setForeground(ModernColors.muted());
        keyLink.setForeground(ModernColors.accent());
        keyLink.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        keyLink.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                browse(shown.keyPage());
            }
        });

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(16, 16, 8, 16));
        int row = 0;
        addRow(form, row++, text("modern_ai_provider"), providers); // $NON-NLS-1$
        addRow(form, row++, text("modern_ai_api_key"), key); // $NON-NLS-1$
        addRow(form, row++, null, remember);
        JPanel hints = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        hints.add(keyHint);
        hints.add(keyLink);
        addRow(form, row++, null, hints);
        addRow(form, row++, text("modern_ai_server"), url); // $NON-NLS-1$
        JPanel modelRow = new JPanel(new BorderLayout(6, 0));
        modelRow.add(model, BorderLayout.CENTER);
        modelRow.add(loadModels, BorderLayout.EAST);
        addRow(form, row++, text("modern_ai_model"), modelRow); // $NON-NLS-1$
        addRow(form, row++, null, status);
        JLabel privacy = new JLabel("<html><div style='width:360px'>" + text("modern_ai_privacy") + "</div></html>");
        privacy.setForeground(ModernColors.muted());
        addRow(form, row, null, privacy);

        JButton test = new JButton(text("modern_ai_test")); // $NON-NLS-1$
        test.addActionListener(e -> check(false));
        loadModels.addActionListener(e -> check(true));
        JButton ok = new JButton(text("modern_ai_save")); // $NON-NLS-1$
        ok.addActionListener(e -> save());
        JButton cancel = new JButton(JMeterUtils.getResString("cancel")); // $NON-NLS-1$
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setBorder(BorderFactory.createEmptyBorder(8, 16, 16, 16));
        buttons.add(test, BorderLayout.WEST);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
        right.add(cancel);
        right.add(ok);
        buttons.add(right, BorderLayout.EAST);

        getContentPane().add(form, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(ok);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"), // $NON-NLS-1$
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        getRootPane().putClientProperty(FlatClientProperties.TITLE_BAR_SHOW_ICON, false);
        getRootPane().setWindowDecorationStyle(JRootPane.PLAIN_DIALOG);

        providers.setSelectedItem(AiSettings.provider());
        showProvider(AiSettings.provider());
        providers.addActionListener(e -> {
            keep();
            showProvider((AiProvider) providers.getSelectedItem());
        });
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    /**
     * Shows the dialog.
     *
     * @param owner the window it belongs to
     * @return whether the user saved a change
     */
    static boolean edit(Window owner) {
        AiSettingsDialog dialog = new AiSettingsDialog(owner);
        dialog.setVisible(true);
        return dialog.saved;
    }

    private static String text(String key) {
        return JMeterUtils.getResString(key);
    }

    private static void addRow(JPanel form, int row, String label, JComponent field) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(4, 0, 4, 10);
        c.anchor = GridBagConstraints.LINE_START;
        if (label != null) {
            c.gridx = 0;
            form.add(new JLabel(label), c);
        }
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(label == null ? 0 : 4, 0, 4, 0);
        form.add(field, c);
    }

    /** Remembers what was typed for the provider on screen. */
    private void keep() {
        if (shown != null) {
            edits.put(shown, new String[] {new String(key.getPassword()), url.getText(), modelText(),
                    Boolean.toString(remember.isSelected())});
        }
    }

    private String modelText() {
        Object item = model.getEditor().getItem();
        return item == null ? "" : item.toString().trim(); // $NON-NLS-1$
    }

    private void showProvider(AiProvider provider) {
        shown = provider;
        String[] typed = edits.get(provider);
        key.setText(typed != null ? typed[0] : AiSettings.typedKey(provider));
        url.setText(typed != null ? typed[1] : AiSettings.baseUrl(provider));
        String current = typed != null ? typed[2] : AiSettings.model(provider);
        model.setModel(new DefaultComboBoxModel<>(current.isEmpty() ? new String[0] : new String[] {current}));
        model.getEditor().setItem(current);
        remember.setSelected(typed != null ? Boolean.parseBoolean(typed[3]) : AiSettings.isKeyRemembered(provider));
        key.setEnabled(provider.needsKey());
        remember.setEnabled(provider.needsKey());
        if (!provider.needsKey()) {
            keyHint.setText(text(provider == AiProvider.OLLAMA ? "modern_ai_no_key_ollama" : "modern_ai_no_key")); // $NON-NLS-1$ // $NON-NLS-2$
        } else {
            boolean fromEnv = System.getenv(provider.keyVariable()) != null;
            keyHint.setText(MessageFormat.format(text(fromEnv ? "modern_ai_key_env_set" : "modern_ai_key_env"), // $NON-NLS-1$ // $NON-NLS-2$
                    provider.keyVariable()) + "  "); // $NON-NLS-1$
        }
        keyLink.setText(provider.keyPage() == null ? "" : text(provider.needsKey() ? "modern_ai_get_key" : "modern_ai_get_ollama"));
        status.setText(" "); // $NON-NLS-1$
        if (provider.defaultModel().isEmpty() && current.isEmpty()) {
            status.setText(text("modern_ai_pick_model")); // $NON-NLS-1$
            status.setForeground(ModernColors.muted());
        }
    }

    private AiClient client() {
        String typedKey = new String(key.getPassword()).trim();
        String apiKey = typedKey.isEmpty() && shown.keyVariable() != null ? System.getenv(shown.keyVariable()) : typedKey;
        return new AiClient(shown, url.getText().trim(), apiKey == null ? "" : apiKey.trim(), modelText()); // $NON-NLS-1$
    }

    /** Lists the models, which also checks the server and the key; fills the model list when asked to. */
    private void check(boolean fill) {
        AiProvider provider = shown;
        AiClient client = client();
        status.setForeground(ModernColors.muted());
        status.setText(text("modern_ai_checking")); // $NON-NLS-1$
        loadModels.setEnabled(false);
        Thread worker = new Thread(() -> {
            List<String> ids = null;
            String error = null;
            try {
                ids = client.models();
            } catch (IOException e) {
                error = e.getMessage() != null ? e.getMessage() : e.toString();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                error = e.toString();
            }
            List<String> found = ids;
            String failure = error;
            SwingUtilities.invokeLater(() -> showCheck(provider, found, failure, fill));
        }, "AI assistant settings"); // $NON-NLS-1$
        worker.setDaemon(true);
        worker.start();
    }

    private void showCheck(AiProvider provider, List<String> ids, String error, boolean fill) {
        loadModels.setEnabled(true);
        if (provider != shown) {
            return;
        }
        if (error != null) {
            status.setForeground(ModernColors.palette(ModernColors.RED));
            status.setText(shorten(error));
            return;
        }
        status.setForeground(ModernColors.palette(ModernColors.GREEN));
        status.setText(MessageFormat.format(text("modern_ai_connected"), ids.size())); // $NON-NLS-1$
        if (fill) {
            fillModels(ids);
        }
    }

    private void fillModels(List<String> ids) {
        String current = modelText();
        DefaultComboBoxModel<String> items = new DefaultComboBoxModel<>(ids.toArray(new String[0]));
        model.setModel(items);
        model.getEditor().setItem(current.isEmpty() && !ids.isEmpty() ? ids.get(0) : current);
        if (!ids.isEmpty()) {
            model.showPopup();
        }
    }

    private static String shorten(String message) {
        String text = message.length() > 120 ? message.substring(0, 120) + "..." : message; // $NON-NLS-1$
        return "<html><div style='width:360px'>" + text.replace("<", "&lt;") + "</div></html>"; // $NON-NLS-1$ // $NON-NLS-2$ // $NON-NLS-3$ // $NON-NLS-4$
    }

    private void save() {
        keep();
        for (Map.Entry<AiProvider, String[]> entry : edits.entrySet()) {
            AiProvider provider = entry.getKey();
            String[] typed = entry.getValue();
            if (provider.needsKey()) {
                AiSettings.setApiKey(provider, typed[0], Boolean.parseBoolean(typed[3]));
            }
            AiSettings.setBaseUrl(provider, typed[1]);
            AiSettings.setModel(provider, typed[2]);
        }
        AiSettings.setProvider(shown);
        saved = true;
        dispose();
    }

    private static void browse(String page) {
        if (page == null) {
            return;
        }
        try {
            Desktop.getDesktop().browse(URI.create(page));
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            // no browser to open: the address stays in the tooltip
        }
    }
}
