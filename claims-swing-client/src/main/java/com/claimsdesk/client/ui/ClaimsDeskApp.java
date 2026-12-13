package com.claimsdesk.client.ui;

import javax.swing.*;

public class ClaimsDeskApp {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            LoginDialog login = new LoginDialog(null);
            login.setVisible(true);
            if (login.getConnectedClient() == null || login.getSession() == null) {
                System.exit(0);
                return;
            }
            ClaimsDeskFrame frame = new ClaimsDeskFrame(login.getConnectedClient());
            frame.setVisible(true);
        });
    }
}
