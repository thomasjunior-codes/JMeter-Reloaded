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
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;

import org.apache.jmeter.gui.GuiPackage;
import org.apache.jmeter.gui.action.AiPlanLoader;
import org.apache.jmeter.util.JMeterUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

/**
 * The AI assistant: a chat with the provider the user set up, where a reply that holds a test plan offers to open it,
 * or to add it to the open plan. The open plan goes with each message while "Share the open plan" is ticked.
 */
final class AiChatPanel extends Surface {
    private static final Logger log = LoggerFactory.getLogger(AiChatPanel.class);
    private static final long serialVersionUID = 1L;
    private static final Executor WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AI assistant"); // $NON-NLS-1$
        t.setDaemon(true);
        return t;
    });
    private static final int GAP = 12;

    private final MessageList messages = new MessageList();
    private final JScrollPane scroll;
    private final JTextArea input = new PromptArea(text("modern_ai_placeholder")); // $NON-NLS-1$
    private final JButton sendButton;
    private final JCheckBox sharePlan = new JCheckBox(text("modern_ai_share_plan"), AiSettings.sharePlan()); // $NON-NLS-1$
    private final JButton modelChip;
    private final transient List<AiClient.Message> history = new ArrayList<>();
    private transient AiClient client;
    private String lastSharedPlan;

    AiChatPanel() {
        super(new BorderLayout(), ModernColors::editor);

        modelChip = new JButton(TablerIcon.of("sparkles", 16).withColor(ModernColors::accent)); // $NON-NLS-1$
        modelChip.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        modelChip.setFocusable(false);
        modelChip.setIconTextGap(UIScale.scale(6));
        modelChip.setToolTipText(text("modern_ai_settings")); // $NON-NLS-1$
        modelChip.addActionListener(e -> openSettings());
        JButton newChat = ExplorerPanel.iconButton("plus", text("modern_ai_new_chat")); // $NON-NLS-1$ // $NON-NLS-2$
        newChat.addActionListener(e -> newChat());
        JButton settings = ExplorerPanel.iconButton("adjustments", text("modern_ai_settings")); // $NON-NLS-1$ // $NON-NLS-2$
        settings.addActionListener(e -> openSettings());
        Surface bar = new Surface(new BorderLayout(), ModernColors::editor).withLines(BOTTOM);
        bar.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        bar.add(modelChip, BorderLayout.WEST);
        Surface actions = new Surface(new FlowLayout(FlowLayout.RIGHT, 0, 0), ModernColors::editor);
        actions.add(newChat);
        actions.add(settings);
        bar.add(actions, BorderLayout.EAST);
        add(bar, BorderLayout.NORTH);

        messages.setBorder(BorderFactory.createEmptyBorder(GAP, GAP, GAP, GAP));
        scroll = new JScrollPane(messages, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setOpaque(false);
        scroll.setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(UIScale.scale(16));
        scroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                // wrapped text needs its height measured again at the new width
                messages.revalidate();
            }
        });
        add(scroll, BorderLayout.CENTER);

        sendButton = new JButton();
        sendButton.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        sendButton.setFocusable(false);
        sendButton.addActionListener(e -> {
            if (client != null) {
                client.cancel();
            } else {
                sendInput();
            }
        });
        add(composer(), BorderLayout.SOUTH);
        updateBusy();
        refresh();
    }

    private static String text(String key) {
        return JMeterUtils.getResString(key);
    }

    private static String format(String key, Object... args) {
        return MessageFormat.format(text(key), args);
    }

    private JComponent composer() {
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        input.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "ai-send"); // $NON-NLS-1$
        input.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK), "insert-break"); // $NON-NLS-1$
        input.getActionMap().put("ai-send", new AbstractAction() { // $NON-NLS-1$
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                if (client == null) {
                    sendInput();
                }
            }
        });
        JScrollPane inputScroll = new JScrollPane(input, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        inputScroll.putClientProperty(FlatClientProperties.STYLE, "arc: 12"); // $NON-NLS-1$

        sharePlan.setFocusable(false);
        sharePlan.addActionListener(e -> AiSettings.setSharePlan(sharePlan.isSelected()));
        Surface row = new Surface(new BorderLayout(), ModernColors::editor);
        row.add(sharePlan, BorderLayout.WEST);
        row.add(sendButton, BorderLayout.EAST);

        Surface box = new Surface(new BorderLayout(0, UIScale.scale(6)), ModernColors::editor).withLines(TOP);
        box.setBorder(BorderFactory.createEmptyBorder(GAP, GAP, 8, GAP));
        box.add(inputScroll, BorderLayout.CENTER);
        box.add(row, BorderLayout.SOUTH);
        return box;
    }

    /** Shows the provider and model in use, and the welcome page while the chat is empty. */
    private void refresh() {
        AiProvider provider = AiSettings.provider();
        String model = AiSettings.model(provider);
        modelChip.setText(provider + " - " + (model.isBlank() ? text("modern_ai_choose_model") : model)); // $NON-NLS-1$ // $NON-NLS-2$
        if (history.isEmpty() && client == null) {
            showWelcome();
        }
    }

    private void openSettings() {
        if (AiSettingsDialog.edit(SwingUtilities.getWindowAncestor(this))) {
            refresh();
        }
    }

    private void newChat() {
        AiClient running = client;
        client = null;
        if (running != null) {
            running.cancel();
        }
        history.clear();
        lastSharedPlan = null;
        updateBusy();
        refresh();
        input.requestFocusInWindow();
    }

    private void showWelcome() {
        messages.removeAll();
        JLabel icon = new JLabel(TablerIcon.of("sparkles", 32).withColor(ModernColors::accent)); // $NON-NLS-1$
        icon.setAlignmentX(Component.LEFT_ALIGNMENT);
        messages.add(icon);
        messages.add(Box.createVerticalStrut(UIScale.scale(8)));
        JLabel title = new JLabel(text("modern_ai_title")); // $NON-NLS-1$
        Font font = UIManager.getFont("Label.font"); // $NON-NLS-1$
        title.setFont(font.deriveFont(Font.BOLD, font.getSize2D() * 1.3f));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        messages.add(title);
        messages.add(Box.createVerticalStrut(UIScale.scale(6)));
        messages.add(muted(text("modern_ai_intro"))); // $NON-NLS-1$
        messages.add(Box.createVerticalStrut(UIScale.scale(GAP)));
        if (!AiSettings.isReady(AiSettings.provider())) {
            Card connect = new Card(new BorderLayout(0, UIScale.scale(6)),
                    () -> ModernColors.mix(ModernColors.accent(), ModernColors.editor(), 0.12f));
            connect.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
            JLabel heading = new JLabel(text("modern_ai_connect")); // $NON-NLS-1$
            heading.setFont(heading.getFont().deriveFont(Font.BOLD));
            connect.add(heading, BorderLayout.NORTH);
            connect.add(muted(text("modern_ai_connect_hint")), BorderLayout.CENTER); // $NON-NLS-1$
            JButton setUp = new JButton(text("modern_ai_set_up")); // $NON-NLS-1$
            setUp.addActionListener(e -> openSettings());
            JPanel buttons = transparent(new FlowLayout(FlowLayout.LEFT, 0, 0));
            buttons.add(setUp);
            connect.add(buttons, BorderLayout.SOUTH);
            messages.add(connect);
            messages.add(Box.createVerticalStrut(UIScale.scale(GAP)));
        }
        for (int i = 1; i <= 4; i++) {
            String suggestion = text("modern_ai_suggestion_" + i); // $NON-NLS-1$
            Card chip = new Card(new BorderLayout(), () -> ModernColors.mix(ModernColors.foreground(), ModernColors.editor(), 0.06f));
            chip.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
            JTextArea label = prose(suggestion);
            label.setFocusable(false);
            chip.add(label, BorderLayout.CENTER);
            java.awt.event.MouseAdapter click = new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    input.setText(suggestion);
                    input.requestFocusInWindow();
                }
            };
            chip.addMouseListener(click);
            label.addMouseListener(click);
            label.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            chip.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            messages.add(chip);
            messages.add(Box.createVerticalStrut(UIScale.scale(6)));
        }
        messages.revalidate();
        messages.repaint();
    }

    private void sendInput() {
        String prompt = input.getText().strip();
        if (prompt.isEmpty()) {
            return;
        }
        input.setText(""); // $NON-NLS-1$
        send(prompt);
    }

    /** Sends a message and streams the reply into the chat. */
    void send(String prompt) {
        send(prompt, prompt);
    }

    /**
     * Sends a message and streams the reply into the chat.
     *
     * @param shown what the user's bubble shows
     * @param prompt what is sent
     */
    void send(String shown, String prompt) {
        if (client != null) {
            return;
        }
        if (!AiSettings.isReady(AiSettings.provider())) {
            input.setText(prompt);
            openSettings();
            return;
        }
        if (history.isEmpty()) {
            messages.removeAll();
        }
        String previousPlan = lastSharedPlan;
        String content = prompt;
        boolean withPlan = false;
        if (sharePlan.isSelected()) {
            String plan = AiPlans.currentPlan();
            if (plan != null) {
                withPlan = true;
                if (plan.equals(lastSharedPlan)) {
                    content = "(The open test plan is unchanged since my last message.)\n\n" + prompt; // $NON-NLS-1$
                } else {
                    content = "The open test plan:\n```xml\n" + plan + "\n```\n\n" + prompt; // $NON-NLS-1$ // $NON-NLS-2$
                    lastSharedPlan = plan;
                }
            }
        }
        history.add(new AiClient.Message(true, content, null));
        addView(userBubble(shown, withPlan));
        AssistantView view = new AssistantView(this::send);
        addView(view);
        view.render("", false); // $NON-NLS-1$

        AiClient call = AiClient.fromSettings();
        client = call;
        updateBusy();
        List<AiClient.Message> conversation = List.copyOf(history);
        StringBuilder live = new StringBuilder();
        AtomicBoolean changed = new AtomicBoolean();
        Timer repaint = new Timer(100, e -> {
            if (changed.getAndSet(false)) {
                String sofar;
                synchronized (live) {
                    sofar = live.toString();
                }
                boolean bottom = atBottom();
                view.render(sofar, false);
                stickToBottom(bottom);
            }
        });
        repaint.start();
        WORKER.execute(() -> {
            try {
                AiClient.Reply reply = call.send(AiPlans.SYSTEM_PROMPT, conversation, piece -> {
                    synchronized (live) {
                        live.append(piece);
                    }
                    changed.set(true);
                });
                SwingUtilities.invokeLater(() -> finish(call, view, reply, repaint, previousPlan, shown, prompt));
            } catch (IOException | RuntimeException e) {
                SwingUtilities.invokeLater(() -> fail(call, view, e, repaint, previousPlan, shown, prompt));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                SwingUtilities.invokeLater(() -> fail(call, view, e, repaint, previousPlan, shown, prompt));
            }
        });
    }

    private void finish(AiClient call, AssistantView view, AiClient.Reply reply, Timer repaint, String previousPlan,
            String shown, String prompt) {
        repaint.stop();
        if (call != client) {
            // the chat was cleared meanwhile
            return;
        }
        boolean bottom = atBottom();
        client = null;
        updateBusy();
        if (reply.refused()) {
            dropLastTurn(previousPlan);
            view.render("", true); // $NON-NLS-1$
            view.notice(text("modern_ai_refused"), ModernColors.AMBER, retry(shown, prompt, view)); // $NON-NLS-1$
        } else {
            history.add(new AiClient.Message(false, reply.text.toString(), reply.content));
            view.render(reply.text.toString(), true);
            if ("max_tokens".equals(reply.stopReason) || "length".equals(reply.stopReason)) { // $NON-NLS-1$ // $NON-NLS-2$
                view.notice(text("modern_ai_cut_off"), ModernColors.AMBER); // $NON-NLS-1$
            }
        }
        stickToBottom(bottom);
    }

    private void fail(AiClient call, AssistantView view, Exception e, Timer repaint, String previousPlan,
            String shown, String prompt) {
        repaint.stop();
        if (call != client) {
            return;
        }
        client = null;
        updateBusy();
        dropLastTurn(previousPlan);
        view.settle();
        if (call.isCancelled()) {
            view.notice(text("modern_ai_stopped"), null); // $NON-NLS-1$
        } else {
            String message = e.getMessage() != null ? e.getMessage() : e.toString();
            JButton settings = new JButton(text("modern_ai_settings")); // $NON-NLS-1$
            settings.addActionListener(ev -> openSettings());
            view.notice(message, ModernColors.RED, retry(shown, prompt, view), settings);
        }
        stickToBottom(true);
    }

    /** Forgets the user's last message, which got no reply, so the conversation stays well formed. */
    private void dropLastTurn(String previousPlan) {
        if (!history.isEmpty() && history.get(history.size() - 1).user()) {
            history.remove(history.size() - 1);
        }
        lastSharedPlan = previousPlan;
    }

    private JButton retry(String shown, String prompt, AssistantView view) {
        JButton retry = new JButton(text("modern_ai_retry")); // $NON-NLS-1$
        retry.addActionListener(e -> {
            if (client != null) {
                return;
            }
            // the reply and the bubble of the message are drawn again by send
            messages.remove(view);
            trimTrailingStruts();
            int last = messages.getComponentCount() - 1;
            if (last >= 0 && messages.getComponent(last) instanceof Card) {
                messages.remove(last);
                trimTrailingStruts();
            }
            send(shown, prompt);
        });
        return retry;
    }

    private void trimTrailingStruts() {
        while (messages.getComponentCount() > 0 && messages.getComponent(messages.getComponentCount() - 1) instanceof Box.Filler) {
            messages.remove(messages.getComponentCount() - 1);
        }
    }

    private void updateBusy() {
        boolean busy = client != null;
        sendButton.setIcon(TablerIcon.of(busy ? "player-stop" : "send", 18) // $NON-NLS-1$ // $NON-NLS-2$
                .withColor(() -> busy ? ModernColors.palette(ModernColors.RED) : ModernColors.accent()));
        sendButton.setToolTipText(text(busy ? "modern_ai_stop" : "modern_ai_send")); // $NON-NLS-1$ // $NON-NLS-2$
    }

    private void addView(JComponent view) {
        view.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (messages.getComponentCount() > 0) {
            messages.add(Box.createVerticalStrut(UIScale.scale(GAP)));
        }
        messages.add(view);
        messages.revalidate();
        messages.repaint();
        stickToBottom(true);
    }

    private boolean atBottom() {
        JScrollBar bar = scroll.getVerticalScrollBar();
        return bar.getValue() + bar.getVisibleAmount() >= bar.getMaximum() - UIScale.scale(48);
    }

    private void stickToBottom(boolean bottom) {
        if (bottom) {
            SwingUtilities.invokeLater(() -> {
                JScrollBar bar = scroll.getVerticalScrollBar();
                bar.setValue(bar.getMaximum());
            });
        }
    }

    private static JComponent userBubble(String prompt, boolean withPlan) {
        Card bubble = new Card(new BorderLayout(0, UIScale.scale(4)),
                () -> ModernColors.mix(ModernColors.accent(), ModernColors.editor(), 0.16f));
        bubble.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        bubble.add(prose(prompt), BorderLayout.CENTER);
        if (withPlan) {
            JLabel note = new JLabel(text("modern_ai_with_plan"), // $NON-NLS-1$
                    TablerIcon.of("file-text", 14).withColor(ModernColors::muted), SwingConstants.LEFT); // $NON-NLS-1$
            note.setForeground(ModernColors.muted());
            note.setFont(note.getFont().deriveFont(note.getFont().getSize2D() * 0.9f));
            bubble.add(note, BorderLayout.SOUTH);
        }
        return bubble;
    }

    static JTextArea prose(String text) {
        JTextArea area = new JTextArea(text);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setEditable(false);
        area.setOpaque(false);
        area.setBorder(BorderFactory.createEmptyBorder());
        area.setFont(UIManager.getFont("Label.font")); // $NON-NLS-1$
        area.setAlignmentX(Component.LEFT_ALIGNMENT);
        return area;
    }

    static JTextArea muted(String text) {
        JTextArea area = prose(text);
        area.setForeground(ModernColors.muted());
        return area;
    }

    static JPanel transparent(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        return panel;
    }

    static JComponent codeBlock(String code) {
        Card card = new Card(new BorderLayout(), () -> ModernColors.mix(ModernColors.foreground(), ModernColors.editor(), 0.05f));
        card.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        JTextArea area = new JTextArea(code);
        area.setEditable(false);
        area.setOpaque(false);
        area.setBorder(BorderFactory.createEmptyBorder());
        Font label = UIManager.getFont("Label.font"); // $NON-NLS-1$
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, label.getSize()));
        area.setLineWrap(true);
        card.add(area, BorderLayout.CENTER);
        return card;
    }

    /** A reply: prose, code and test plans, drawn again as it streams. */
    private static final class AssistantView extends JPanel {
        private static final long serialVersionUID = 1L;
        private final transient BiConsumer<String, String> ask;
        private final JPanel body = transparent(null);
        private final JPanel notices = transparent(null);
        private String shown = ""; // $NON-NLS-1$

        AssistantView(BiConsumer<String, String> ask) {
            super(new BorderLayout());
            this.ask = ask;
            setOpaque(false);
            body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
            notices.setLayout(new BoxLayout(notices, BoxLayout.Y_AXIS));
            add(body, BorderLayout.CENTER);
            add(notices, BorderLayout.SOUTH);
        }

        void render(String reply, boolean done) {
            shown = reply;
            body.removeAll();
            if (reply.isEmpty() && !done) {
                body.add(muted(text("modern_ai_thinking"))); // $NON-NLS-1$
            }
            boolean first = true;
            for (AiPlans.Segment segment : AiPlans.segments(reply)) {
                if (!first) {
                    body.add(Box.createVerticalStrut(UIScale.scale(8)));
                }
                first = false;
                if (!segment.code()) {
                    body.add(prose(segment.text()));
                } else if (segment.isPlan() && segment.complete() && done) {
                    body.add(new PlanCard(AiPlans.extractPlan("```xml\n" + segment.text() + "\n```"), ask)); // $NON-NLS-1$ // $NON-NLS-2$
                } else if (segment.isPlan() || !segment.complete() && "xml".equalsIgnoreCase(segment.language())) { // $NON-NLS-1$
                    JLabel writing = new JLabel(format("modern_ai_writing_plan", segment.text().lines().count()), // $NON-NLS-1$
                            TablerIcon.of("file-text", 16).withColor(ModernColors::muted), SwingConstants.LEFT); // $NON-NLS-1$
                    writing.setForeground(ModernColors.muted());
                    writing.setAlignmentX(Component.LEFT_ALIGNMENT);
                    body.add(writing);
                } else {
                    body.add(codeBlock(segment.text()));
                }
            }
            revalidate();
            repaint();
        }

        /** Draws the text received so far as final, which drops the "Thinking..." line. */
        void settle() {
            render(shown, true);
        }

        void notice(String message, String color, JButton... actions) {
            notices.add(Box.createVerticalStrut(UIScale.scale(8)));
            JTextArea note = prose(message);
            note.setForeground(color == null ? ModernColors.muted() : ModernColors.palette(color));
            notices.add(note);
            if (actions.length > 0) {
                JPanel row = transparent(new FlowLayout(FlowLayout.LEFT, 0, UIScale.scale(6)));
                for (JButton action : actions) {
                    row.add(action);
                    row.add(Box.createHorizontalStrut(UIScale.scale(6)));
                }
                notices.add(row);
            }
            revalidate();
            repaint();
        }
    }

    /** A test plan in a reply, with the buttons that apply it to the open plan, open it or add it to the open plan. */
    private static final class PlanCard extends Card {
        private static final long serialVersionUID = 1L;
        private final String plan;
        private final transient BiConsumer<String, String> ask;
        private final JPanel extra = transparent(null);
        private JComponent xml;
        private JPanel status;

        PlanCard(String plan, BiConsumer<String, String> ask) {
            super(new BorderLayout(0, UIScale.scale(8)), () -> ModernColors.mix(ModernColors.foreground(), ModernColors.editor(), 0.06f));
            this.plan = plan;
            this.ask = ask;
            setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
            List<String> names = AiPlans.elementNames(plan);
            JLabel title = new JLabel(text("modern_ai_plan"), // $NON-NLS-1$
                    TablerIcon.of("file-text", 16).withColor(ModernColors::accent), SwingConstants.LEFT); // $NON-NLS-1$
            title.setFont(title.getFont().deriveFont(Font.BOLD));
            title.setIconTextGap(UIScale.scale(6));
            JPanel head = transparent(new BorderLayout(0, UIScale.scale(2)));
            head.add(title, BorderLayout.NORTH);
            String outline = String.join(" > ", names.subList(0, Math.min(names.size(), 6))) // $NON-NLS-1$
                    + (names.size() > 6 ? " ..." : ""); // $NON-NLS-1$ // $NON-NLS-2$
            head.add(muted(format("modern_ai_plan_elements", names.size()) + ": " + outline), BorderLayout.CENTER); // $NON-NLS-1$ // $NON-NLS-2$
            add(head, BorderLayout.NORTH);

            JButton apply = new JButton(text("modern_ai_apply_plan")); // $NON-NLS-1$
            apply.setToolTipText(text("modern_ai_apply_tip")); // $NON-NLS-1$
            apply.putClientProperty(FlatClientProperties.STYLE, "background: $Button.default.background; foreground: $Button.default.foreground;" // $NON-NLS-1$
                    + " borderColor: $Button.default.borderColor"); // $NON-NLS-1$
            apply.addActionListener(e -> apply());
            JButton open = new JButton(text("modern_ai_open_plan")); // $NON-NLS-1$
            open.addActionListener(e -> load(false));
            JButton merge = new JButton(text("modern_ai_merge_plan")); // $NON-NLS-1$
            merge.addActionListener(e -> load(true));
            JButton view = new JButton(text("modern_ai_view_xml")); // $NON-NLS-1$
            view.addActionListener(e -> toggleXml(view));
            JButton copy = new JButton(text("modern_ai_copy")); // $NON-NLS-1$
            copy.addActionListener(e -> {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(plan), null);
                copy.setText(text("modern_ai_copied")); // $NON-NLS-1$
            });
            JPanel buttons = transparent(new WrapLayout(UIScale.scale(6)));
            buttons.add(apply);
            buttons.add(open);
            buttons.add(merge);
            buttons.add(view);
            buttons.add(copy);
            add(buttons, BorderLayout.CENTER);
            extra.setLayout(new BoxLayout(extra, BoxLayout.Y_AXIS));
            add(extra, BorderLayout.SOUTH);
        }

        private void toggleXml(JButton view) {
            if (xml == null) {
                xml = codeBlock(plan);
                xml.setAlignmentX(Component.LEFT_ALIGNMENT);
                extra.add(xml, 0);
                view.setText(text("modern_ai_hide_xml")); // $NON-NLS-1$
            } else {
                extra.remove(xml);
                xml = null;
                view.setText(text("modern_ai_view_xml")); // $NON-NLS-1$
            }
            revalidate();
            repaint();
        }

        /** @return the plan in a file JMeter has loaded once, or null after showing why it cannot be used now */
        private File checked() {
            if (RunState.isAnyRunning()) {
                showStatus(text("modern_ai_test_running"), ModernColors.AMBER); // $NON-NLS-1$
                return null;
            }
            try {
                return AiPlans.checkedFile(plan);
            } catch (IOException e) {
                refused(e);
                return null;
            }
        }

        /** Says why the plan was not loaded and offers to send that back to the assistant. */
        private void refused(IOException e) {
            String reason = e.getMessage() == null ? e.toString() : e.getMessage().strip();
            String why = reason.length() > 1500 ? reason.substring(0, 1500) + "..." : reason; // $NON-NLS-1$
            String shortReason = AiPlans.shortReason(reason);
            JButton fix = new JButton(text("modern_ai_fix_plan")); // $NON-NLS-1$
            fix.addActionListener(ev -> ask.accept(format("modern_ai_fix_shown", shortReason), // $NON-NLS-1$
                    format("modern_ai_fix_request", why))); // $NON-NLS-1$
            showStatus(format("modern_ai_plan_invalid", shortReason), ModernColors.RED, fix); // $NON-NLS-1$
        }

        private void load(boolean merge) {
            File file = checked();
            if (file != null) {
                AiPlanLoader.load(this, file, merge);
            }
        }

        /** Replaces the open plan, keeping its file; offers to bring back the plan as it was. */
        private void apply() {
            File file = checked();
            if (file == null) {
                return;
            }
            File before = snapshot();
            try {
                AiPlanLoader.apply(this, file);
            } catch (IOException e) {
                if (before != null) {
                    bringBack(before);
                }
                refused(e);
                return;
            }
            GuiPackage gui = GuiPackage.getInstance();
            String target = gui == null ? null : gui.getTestPlanFile();
            String message = target == null ? text("modern_ai_applied_unsaved") // $NON-NLS-1$
                    : format("modern_ai_applied", new File(target).getName()); // $NON-NLS-1$
            if (before == null) {
                showStatus(message, ModernColors.GREEN);
                return;
            }
            JButton undo = new JButton(text("modern_ai_undo_apply")); // $NON-NLS-1$
            undo.addActionListener(e -> undo(before));
            showStatus(message, ModernColors.GREEN, undo);
        }

        private void undo(File before) {
            if (RunState.isAnyRunning()) {
                showStatus(text("modern_ai_test_running"), ModernColors.AMBER); // $NON-NLS-1$
                return;
            }
            try {
                AiPlanLoader.apply(this, before);
                showStatus(text("modern_ai_undone"), null); // $NON-NLS-1$
            } catch (IOException e) {
                showStatus(AiPlans.shortReason(e.getMessage()), ModernColors.RED);
            }
        }

        /** Puts the plan back after a change that failed half way; the status keeps saying why it failed. */
        private void bringBack(File before) {
            try {
                AiPlanLoader.apply(this, before);
            } catch (IOException e) {
                log.warn("Could not restore the plan from {}", before, e); // $NON-NLS-1$
            }
        }

        /** @return the open plan, unsaved edits included, in a temporary file, or null when there is none */
        private static File snapshot() {
            String current = AiPlans.currentPlan();
            if (current == null) {
                return null;
            }
            try {
                File file = File.createTempFile("ai-before-", ".jmx"); // $NON-NLS-1$ // $NON-NLS-2$
                file.deleteOnExit();
                Files.writeString(file.toPath(), current, StandardCharsets.UTF_8);
                return file;
            } catch (IOException e) {
                return null;
            }
        }

        /** Shows the outcome of the last action under the buttons, in place of the previous one. */
        private void showStatus(String message, String color, JButton... actions) {
            if (status != null) {
                extra.remove(status);
            }
            status = transparent(null);
            status.setLayout(new BoxLayout(status, BoxLayout.Y_AXIS));
            status.add(Box.createVerticalStrut(UIScale.scale(6)));
            JTextArea note = prose(message);
            note.setForeground(color == null ? ModernColors.muted() : ModernColors.palette(color));
            status.add(note);
            if (actions.length > 0) {
                JPanel row = transparent(new FlowLayout(FlowLayout.LEFT, 0, UIScale.scale(4)));
                for (JButton action : actions) {
                    row.add(action);
                }
                status.add(row);
            }
            extra.add(status);
            revalidate();
            repaint();
            // the card is usually the last thing in the chat, so the outcome would otherwise land out of sight
            JPanel added = status;
            SwingUtilities.invokeLater(() -> added.scrollRectToVisible(new Rectangle(added.getSize())));
        }
    }

    /** The message box: shows a muted hint while it is empty. */
    private static final class PromptArea extends JTextArea {
        private static final long serialVersionUID = 1L;
        private final String hint;

        PromptArea(String hint) {
            super(3, 20);
            this.hint = hint;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getDocument().getLength() > 0) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setColor(ModernColors.muted());
                g2.setFont(getFont());
                java.awt.Insets in = getInsets();
                g2.drawString(hint, in.left, in.top + g2.getFontMetrics().getAscent());
            } finally {
                g2.dispose();
            }
        }
    }

    /** A panel with rounded corners, filled with a theme color. */
    static class Card extends JPanel {
        private static final long serialVersionUID = 1L;
        private final transient Supplier<Color> fill;

        Card(LayoutManager layout, Supplier<Color> fill) {
            super(layout);
            this.fill = fill;
            setOpaque(false);
            setAlignmentX(Component.LEFT_ALIGNMENT);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(fill.get());
                int arc = UIScale.scale(12);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
            } finally {
                g2.dispose();
            }
            super.paintComponent(g);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }
    }

    /** The column of messages; it follows the width of the view, so text wraps. */
    private static final class MessageList extends JPanel implements Scrollable {
        private static final long serialVersionUID = 1L;

        MessageList() {
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return UIScale.scale(16);
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return visibleRect.height;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /** A flow layout whose rows wrap within the width it is given. */
    private static final class WrapLayout extends FlowLayout {
        private static final long serialVersionUID = 1L;

        WrapLayout(int gap) {
            super(FlowLayout.LEFT, gap, gap);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            synchronized (target.getTreeLock()) {
                int width = target.getWidth() > 0 ? target.getWidth() : Integer.MAX_VALUE;
                int x = 0;
                int rowHeight = 0;
                int height = 0;
                for (Component c : target.getComponents()) {
                    Dimension d = c.getPreferredSize();
                    if (x > 0 && x + d.width > width) {
                        height += rowHeight + getVgap();
                        x = 0;
                        rowHeight = 0;
                    }
                    x += d.width + getHgap();
                    rowHeight = Math.max(rowHeight, d.height);
                }
                height += rowHeight + getVgap() * 2;
                return new Dimension(Math.min(width, Math.max(x, 1)), height);
            }
        }
    }
}
