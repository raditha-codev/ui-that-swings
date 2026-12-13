package com.claimsdesk.client.ui;

import com.claimsdesk.client.ObjectStreamClient;
import com.claimsdesk.protocol.SessionInfo;

import javax.swing.*;
import java.awt.*;

public class LoginDialog extends JDialog {
    private final JTextField hostField = new JTextField("localhost", 16);
    private final JTextField portField = new JTextField("9090", 6);
    private final JTextField userField = new JTextField("adjuster1", 16);
    private final JPasswordField passField = new JPasswordField("pass123", 16);
    private final JLabel statusLabel = new JLabel(" ");

    private ObjectStreamClient connectedClient;
    private SessionInfo session;

    public LoginDialog(Frame owner) {
        super(owner, "ClaimsDesk Legacy Login (ObjectStream)", true);
        setLayout(new BorderLayout(10, 10));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 16, 8, 16));
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 4, 4, 4);
        gc.anchor = GridBagConstraints.WEST;

        addRow(form, gc, 0, "Server Host:", hostField);
        addRow(form, gc, 1, "TCP Port:", portField);
        addRow(form, gc, 2, "Username:", userField);
        addRow(form, gc, 3, "Password:", passField);

        statusLabel.setForeground(new Color(180, 30, 30));
        gc.gridx = 0;
        gc.gridy = 4;
        gc.gridwidth = 2;
        form.add(statusLabel, gc);

        JButton loginBtn = new JButton("Connect & Login");
        JButton cancelBtn = new JButton("Cancel");
        loginBtn.addActionListener(e -> doLogin());
        cancelBtn.addActionListener(e -> dispose());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(cancelBtn);
        buttons.add(loginBtn);

        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(loginBtn);
        pack();
        setLocationRelativeTo(owner);
    }

    private void addRow(JPanel panel, GridBagConstraints gc, int row, String label, JComponent field) {
        gc.gridx = 0; gc.gridy = row; gc.gridwidth = 1;
        panel.add(new JLabel(label), gc);
        gc.gridx = 1;
        panel.add(field, gc);
    }

    private void doLogin() {
        try {
            String host = hostField.getText().trim();
            int port = Integer.parseInt(portField.getText().trim());
            ObjectStreamClient client = new ObjectStreamClient(host, port);
            SessionInfo info = client.login(userField.getText().trim(), new String(passField.getPassword()));
            this.connectedClient = client;
            this.session = info;
            dispose();
        } catch (Exception ex) {
            statusLabel.setText("Login failed: " + ex.getMessage());
            pack();
        }
    }

    public ObjectStreamClient getConnectedClient() { return connectedClient; }
    public SessionInfo getSession() { return session; }
}
