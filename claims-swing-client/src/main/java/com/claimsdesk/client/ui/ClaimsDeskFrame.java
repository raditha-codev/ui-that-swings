package com.claimsdesk.client.ui;

import com.claimsdesk.client.ObjectStreamClient;
import com.claimsdesk.protocol.*;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public class ClaimsDeskFrame extends JFrame {
    private final ObjectStreamClient client;
    private final JComboBox<Object> statusFilter = new JComboBox<>();
    private final JTextField searchField = new JTextField(16);
    private final JCheckBox highValueCheck = new JCheckBox("High Value (> $10k)");
    private final JCheckBox assignedToMeCheck = new JCheckBox("Assigned to Me");

    private final DefaultTableModel claimsModel;
    private final JTable claimsTable;
    private final DefaultTableModel lineItemsModel;
    private final DefaultTableModel notesModel;
    private final DefaultTableModel docsModel;
    private final JTable docsTable;
    private final DefaultTableModel auditModel;
    private final DefaultTableModel policyModel;
    private final JTable policyTable;
    private final JTextArea dashboardArea = new JTextArea();

    private List<Claim> currentClaims = new ArrayList<>();
    private List<ClaimDocument> currentDocs = new ArrayList<>();
    private List<PolicyHolder> currentPolicyHolders = new ArrayList<>();

    public ClaimsDeskFrame(ObjectStreamClient client) {
        super("ClaimsDesk Workbench — " + client.getSession().getDisplayName()
                + " (" + client.getSession().getRole() + ")");
        this.client = client;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1200, 760);
        setLocationRelativeTo(null);

        setJMenuBar(buildMenuBar());

        statusFilter.addItem("ALL");
        for (ClaimStatus st : ClaimStatus.values()) statusFilter.addItem(st);

        claimsModel = new DefaultTableModel(
                new Object[]{"Claim #", "Policyholder", "Incident Date", "Provider", "Assigned", "Status", "Billed", "Net Payout", "Ver"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        claimsTable = new JTable(claimsModel);
        claimsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        claimsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) loadSelectedClaimDetails();
        });

        lineItemsModel = new DefaultTableModel(
                new Object[]{"Code", "Description", "Billed", "Allowed", "Deductible", "Approved", "Net"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        notesModel = new DefaultTableModel(
                new Object[]{"Created At", "Author", "Internal", "Note"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        docsModel = new DefaultTableModel(
                new Object[]{"File Name", "Type", "Uploaded By", "Size (KB)", "Uploaded At"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        docsTable = new JTable(docsModel);
        docsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        auditModel = new DefaultTableModel(
                new Object[]{"Timestamp", "Actor", "Action", "From", "To", "Note"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        policyModel = new DefaultTableModel(
                new Object[]{"Policy #", "Name", "Tier", "Active", "Annual Limit", "Coinsurance", "Used", "Remaining", "Util %"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        policyTable = new JTable(policyModel);
        policyTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Claims Queue", buildClaimsTab());
        tabs.addTab("Policyholders", buildPolicyHoldersTab());
        dashboardArea.setEditable(false);
        dashboardArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        tabs.addTab("Dashboard Summary", new JScrollPane(dashboardArea));

        add(tabs, BorderLayout.CENTER);
        refreshAll();
    }

    private JMenuBar buildMenuBar() {
        JMenuBar bar = new JMenuBar();

        JMenu fileMenu = new JMenu("File");
        JMenuItem exportCsvItem = new JMenuItem("Export Claims Queue to CSV...");
        exportCsvItem.addActionListener(e -> exportClaimsCsv());
        JMenuItem logoutItem = new JMenuItem("Logout & Exit");
        logoutItem.addActionListener(e -> {
            try { client.logout(); client.close(); } catch (Exception ignored) {}
            System.exit(0);
        });
        fileMenu.add(exportCsvItem);
        fileMenu.addSeparator();
        fileMenu.add(logoutItem);

        JMenu toolsMenu = new JMenu("Tools");
        JMenuItem syncLedgerItem = new JMenuItem("Sync Legacy Mainframe Ledger");
        syncLedgerItem.addActionListener(e -> invokeLegacyCommand(CommandType.SYNC_LEGACY_LEDGER));
        JMenuItem recalcReservesItem = new JMenuItem("Recalculate Actuarial Reserves");
        recalcReservesItem.addActionListener(e -> invokeLegacyCommand(CommandType.RECALCULATE_RESERVES));
        toolsMenu.add(syncLedgerItem);
        toolsMenu.add(recalcReservesItem);

        bar.add(fileMenu);
        bar.add(toolsMenu);
        return bar;
    }

    private void invokeLegacyCommand(CommandType cmd) {
        try {
            ResponseEnvelope resp = client.send(RequestEnvelope.of(client.getSession().getToken(), cmd));
            if (!resp.isSuccess()) {
                JOptionPane.showMessageDialog(this, resp.getErrorMessage(), "Deprecated Tool", JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Command failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void exportClaimsCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("claims-queue.csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File out = chooser.getSelectedFile();
        if (out.exists()) {
            int overwrite = JOptionPane.showConfirmDialog(this,
                    "File " + out.getName() + " already exists. Overwrite?",
                    "Confirm Overwrite", JOptionPane.YES_NO_OPTION);
            if (overwrite != JOptionPane.YES_OPTION) return;
        }
        try {
            try (BufferedWriter bw = new BufferedWriter(new FileWriter(out))) {
                bw.write("ClaimNumber,Policyholder,IncidentDate,Provider,AssignedTo,Status,TotalBilled,NetPayout,Version\n");
                for (Claim c : currentClaims) {
                    bw.write(String.join(",",
                            csv(c.getClaimNumber()),
                            csv(c.getPolicyHolder() != null ? c.getPolicyHolder().getFullName() : ""),
                            csv(c.getIncidentDate() != null ? c.getIncidentDate().toString() : ""),
                            csv(c.getProviderName()),
                            csv(c.getAssignedAdjuster() != null ? c.getAssignedAdjuster() : ""),
                            csv(c.getStatus().name()),
                            c.getCachedTotalBilled().toPlainString(),
                            c.getCachedNetPayout().toPlainString(),
                            String.valueOf(c.getVersion())));
                    bw.newLine();
                }
            }
            JOptionPane.showMessageDialog(this, "Exported " + currentClaims.size() + " claims to " + out.getName());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static String csv(String s) {
        if (s == null) return "";
        String value = s;
        if (!value.isEmpty()) {
            char first = value.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                value = "'" + value;
            }
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private JPanel buildClaimsTab() {
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        toolbar.add(new JLabel("Status:"));
        toolbar.add(statusFilter);
        toolbar.add(new JLabel("Search:"));
        toolbar.add(searchField);
        toolbar.add(highValueCheck);
        toolbar.add(assignedToMeCheck);

        JButton refreshBtn = new JButton("Search / Refresh");
        JButton newBtn = new JButton("New Claim");
        JButton editBtn = new JButton("Edit Claim");
        JButton assignBtn = new JButton("Assign");
        JButton transitionBtn = new JButton("Transition Status");

        refreshBtn.addActionListener(e -> refreshClaims());
        newBtn.addActionListener(e -> openEditor(null));
        editBtn.addActionListener(e -> {
            Claim sel = selectedClaim();
            if (sel != null) openEditor(sel);
        });
        assignBtn.addActionListener(e -> {
            Claim sel = selectedClaim();
            if (sel != null) openAssignDialog(sel);
        });
        transitionBtn.addActionListener(e -> {
            Claim sel = selectedClaim();
            if (sel != null) openTransition(sel);
        });

        toolbar.add(refreshBtn);
        toolbar.add(newBtn);
        toolbar.add(editBtn);
        toolbar.add(assignBtn);
        toolbar.add(transitionBtn);

        JTabbedPane detailTabs = new JTabbedPane();
        detailTabs.addTab("Line Items", new JScrollPane(new JTable(lineItemsModel)));
        detailTabs.addTab("Notes", buildNotesTab());
        detailTabs.addTab("Documents", buildDocumentsTab());
        detailTabs.addTab("Audit Log", new JScrollPane(new JTable(auditModel)));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(claimsTable), detailTabs);
        split.setDividerLocation(340);

        JPanel panel = new JPanel(new BorderLayout());
        panel.add(toolbar, BorderLayout.NORTH);
        panel.add(split, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildNotesTab() {
        JPanel p = new JPanel(new BorderLayout(6, 6));
        p.add(new JScrollPane(new JTable(notesModel)), BorderLayout.CENTER);

        JPanel addBar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JTextField noteInput = new JTextField(42);
        JCheckBox internalCheck = new JCheckBox("Internal only", true);
        JButton addNoteBtn = new JButton("Add Note");
        addNoteBtn.addActionListener(e -> {
            Claim sel = selectedClaim();
            if (sel == null) {
                JOptionPane.showMessageDialog(this, "Select a claim first.");
                return;
            }
            String text = noteInput.getText().trim();
            if (text.isEmpty()) return;
            try {
                client.addNote(sel.getId(), text, internalCheck.isSelected());
                noteInput.setText("");
                loadSelectedClaimDetails();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Failed to add note: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        addBar.add(new JLabel("New Note:"));
        addBar.add(noteInput);
        addBar.add(internalCheck);
        addBar.add(addNoteBtn);
        p.add(addBar, BorderLayout.SOUTH);
        return p;
    }

    private JPanel buildDocumentsTab() {
        JPanel p = new JPanel(new BorderLayout(6, 6));
        p.add(new JScrollPane(docsTable), BorderLayout.CENTER);

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton attachBtn = new JButton("Attach Document");
        JButton removeBtn = new JButton("Remove Selected");
        attachBtn.addActionListener(e -> openAttachDocumentDialog());
        removeBtn.addActionListener(e -> removeSelectedDocument());
        bar.add(attachBtn);
        bar.add(removeBtn);
        p.add(bar, BorderLayout.SOUTH);
        return p;
    }

    private JPanel buildPolicyHoldersTab() {
        JPanel p = new JPanel(new BorderLayout(6, 6));
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton historyBtn = new JButton("View Claims History");
        JButton editPolicyBtn = new JButton("Edit Limit / Status");
        historyBtn.addActionListener(e -> showPolicyHolderHistory());
        editPolicyBtn.addActionListener(e -> editSelectedPolicyHolder());
        toolbar.add(historyBtn);
        toolbar.add(editPolicyBtn);
        p.add(toolbar, BorderLayout.NORTH);
        p.add(new JScrollPane(policyTable), BorderLayout.CENTER);
        return p;
    }

    private Claim selectedClaim() {
        int idx = claimsTable.getSelectedRow();
        return (idx >= 0 && idx < currentClaims.size()) ? currentClaims.get(idx) : null;
    }

    private void openEditor(Claim claim) {
        try {
            List<PolicyHolder> holders = client.listPolicyHolders();
            ClaimEditorDialog dlg = new ClaimEditorDialog(this, client, claim, holders);
            dlg.setVisible(true);
            if (dlg.getSavedClaim() != null) refreshAll();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openAssignDialog(Claim claim) {
        String current = claim.getAssignedAdjuster() != null ? claim.getAssignedAdjuster() : "";
        String defaultTarget = client.getSession().getRole() == UserRole.SUPERVISOR
                ? current : client.getSession().getUsername();
        String target = (String) JOptionPane.showInputDialog(
                this,
                "Assign claim " + claim.getClaimNumber() + " to username (leave blank to unassign):",
                "Assign Claim",
                JOptionPane.PLAIN_MESSAGE,
                null,
                null,
                defaultTarget);
        if (target == null) return;
        try {
            client.assignClaim(claim.getId(), claim.getVersion(), target.trim());
            refreshAll();
        } catch (ObjectStreamClient.ClientProtocolException ex) {
            JOptionPane.showMessageDialog(this, "[" + ex.getErrorCode() + "] " + ex.getMessage(),
                    "Assignment Rejected", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openAttachDocumentDialog() {
        Claim sel = selectedClaim();
        if (sel == null) {
            JOptionPane.showMessageDialog(this, "Select a claim first.");
            return;
        }
        JTextField fileNameField = new JTextField("supporting_invoice.pdf", 22);
        JComboBox<String> typeCombo = new JComboBox<>(new String[]{"INVOICE", "MEDICAL_REPORT", "PRE_AUTH", "OTHER"});
        JTextField sizeField = new JTextField("128000", 10);
        JPanel form = new JPanel(new GridLayout(3, 2, 6, 6));
        form.add(new JLabel("File Name:")); form.add(fileNameField);
        form.add(new JLabel("Document Type:")); form.add(typeCombo);
        form.add(new JLabel("Size (bytes):")); form.add(sizeField);

        int res = JOptionPane.showConfirmDialog(this, form, "Attach Document to " + sel.getClaimNumber(),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res != JOptionPane.OK_OPTION) return;
        try {
            ClaimDocument doc = new ClaimDocument();
            doc.setClaimId(sel.getId());
            doc.setFileName(fileNameField.getText().trim());
            doc.setDocumentType((String) typeCombo.getSelectedItem());
            doc.setSizeBytes(Long.parseLong(sizeField.getText().trim()));
            doc.setChecksum("sha256:client-" + System.currentTimeMillis());
            client.addDocument(doc);
            loadSelectedClaimDetails();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Attach failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void removeSelectedDocument() {
        int row = docsTable.getSelectedRow();
        if (row < 0 || row >= currentDocs.size()) return;
        ClaimDocument doc = currentDocs.get(row);
        try {
            client.deleteDocument(doc.getId());
            loadSelectedClaimDetails();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Remove failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void showPolicyHolderHistory() {
        int row = policyTable.getSelectedRow();
        if (row < 0 || row >= currentPolicyHolders.size()) return;
        PolicyHolder ph = currentPolicyHolders.get(row);
        StringBuilder sb = new StringBuilder();
        sb.append(ph.getPolicyNumber()).append(" — ").append(ph.getFullName()).append("\n");
        sb.append("Coverage: ").append(ph.getPolicyStartDate()).append(" to ").append(ph.getPolicyEndDate())
                .append(" | Active: ").append(ph.isActive()).append("\n");
        sb.append("Annual Limit: $").append(ph.getAnnualLimit())
                .append(" | Used: $").append(ph.computeApprovedAndPaidTotal())
                .append(" | Remaining: $").append(ph.computeRemainingAnnualLimit()).append("\n\n");
        for (Claim c : ph.getClaims()) {
            sb.append(String.format("  %s | %s | %-10s | Net $%s | %s\n",
                    c.getClaimNumber(), c.getIncidentDate(), c.getStatus(), c.getCachedNetPayout(), c.getSummary()));
        }
        JTextArea area = new JTextArea(sb.toString(), 14, 72);
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "Policyholder Claims History", JOptionPane.PLAIN_MESSAGE);
    }

    private void editSelectedPolicyHolder() {
        int row = policyTable.getSelectedRow();
        if (row < 0 || row >= currentPolicyHolders.size()) return;
        PolicyHolder ph = currentPolicyHolders.get(row);
        JTextField limitField = new JTextField(ph.getAnnualLimit().toPlainString(), 12);
        JCheckBox activeCheck = new JCheckBox("Policy Active", ph.isActive());
        JPanel form = new JPanel(new GridLayout(2, 2, 6, 6));
        form.add(new JLabel("Annual Limit ($):")); form.add(limitField);
        form.add(new JLabel("Status:")); form.add(activeCheck);
        int res = JOptionPane.showConfirmDialog(this, form, "Update " + ph.getPolicyNumber(),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res != JOptionPane.OK_OPTION) return;
        try {
            client.updatePolicyHolder(ph.getId(), new BigDecimal(limitField.getText().trim()), activeCheck.isSelected());
            refreshAll();
        } catch (ObjectStreamClient.ClientProtocolException ex) {
            JOptionPane.showMessageDialog(this, "[" + ex.getErrorCode() + "] " + ex.getMessage(),
                    "Update Rejected", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openTransition(Claim claim) {
        ApprovalDialog dlg = new ApprovalDialog(this, client, claim);
        dlg.setVisible(true);
        if (dlg.getUpdatedClaim() != null) refreshAll();
    }

    private void refreshAll() {
        refreshClaims();
        refreshPolicyHolders();
        refreshDashboard();
    }

    private void refreshClaims() {
        try {
            Object sel = statusFilter.getSelectedItem();
            ClaimStatus st = (sel instanceof ClaimStatus cs) ? cs : null;
            String assignedTo = assignedToMeCheck.isSelected() ? client.getSession().getUsername() : null;
            currentClaims = client.listClaims(st, searchField.getText(), highValueCheck.isSelected(), assignedTo);
            claimsModel.setRowCount(0);
            for (Claim c : currentClaims) {
                claimsModel.addRow(new Object[]{
                        c.getClaimNumber(),
                        c.getPolicyHolder() != null ? c.getPolicyHolder().getFullName() : "",
                        c.getIncidentDate(),
                        c.getProviderName(),
                        c.getAssignedAdjuster() != null ? c.getAssignedAdjuster() : "(unassigned)",
                        c.getStatus(),
                        "$" + c.getCachedTotalBilled(),
                        "$" + c.getCachedNetPayout(),
                        c.getVersion()
                });
            }
            lineItemsModel.setRowCount(0);
            notesModel.setRowCount(0);
            docsModel.setRowCount(0);
            currentDocs = new ArrayList<>();
            auditModel.setRowCount(0);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error loading claims: " + ex.getMessage());
        }
    }

    private void loadSelectedClaimDetails() {
        Claim sel = selectedClaim();
        lineItemsModel.setRowCount(0);
        notesModel.setRowCount(0);
        docsModel.setRowCount(0);
        currentDocs = new ArrayList<>();
        auditModel.setRowCount(0);
        if (sel == null) return;
        for (ClaimLineItem li : sel.getLineItems()) {
            lineItemsModel.addRow(new Object[]{
                    li.getProcedureCode(), li.getDescription(),
                    "$" + li.getBilledAmount(), "$" + li.getAllowedAmount(),
                    "$" + li.getDeductibleApplied(), li.isApproved(), "$" + li.computeLineNetPayout()
            });
        }
        try {
            for (ClaimNote n : client.listNotes(sel.getId())) {
                notesModel.addRow(new Object[]{n.getCreatedAt(), n.getAuthor(), n.isInternalOnly(), n.getBody()});
            }
        } catch (Exception ignored) {}
        try {
            currentDocs = client.listDocuments(sel.getId());
            for (ClaimDocument d : currentDocs) {
                long kb = Math.max(1, d.getSizeBytes() / 1024);
                docsModel.addRow(new Object[]{d.getFileName(), d.getDocumentType(), d.getUploadedBy(), kb, d.getUploadedAt()});
            }
        } catch (Exception ignored) {}
        try {
            for (AuditEntry ae : client.getAuditLog(sel.getId())) {
                auditModel.addRow(new Object[]{
                        ae.getOccurredAt(), ae.getActor(), ae.getAction(),
                        ae.getFromStatus(), ae.getToStatus(), ae.getNote()
                });
            }
        } catch (Exception ignored) {}
    }

    private void refreshPolicyHolders() {
        try {
            currentPolicyHolders = client.listPolicyHolders();
            policyModel.setRowCount(0);
            for (PolicyHolder ph : currentPolicyHolders) {
                BigDecimal used = ph.computeApprovedAndPaidTotal();
                BigDecimal util = ph.getAnnualLimit() != null && ph.getAnnualLimit().compareTo(BigDecimal.ZERO) > 0
                        ? used.multiply(new BigDecimal("100")).divide(ph.getAnnualLimit(), 1, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO;
                policyModel.addRow(new Object[]{
                        ph.getPolicyNumber(), ph.getFullName(),
                        ph.getLegacyTierCode() != null ? ph.getLegacyTierCode() : "",
                        ph.isActive(),
                        "$" + ph.getAnnualLimit(), ph.getCoinsuranceRate(),
                        "$" + used, "$" + ph.computeRemainingAnnualLimit(), util + "%"
                });
            }
        } catch (Exception ignored) {}
    }

    private void refreshDashboard() {
        try {
            DashboardSummary s = client.getDashboardSummary();
            StringBuilder sb = new StringBuilder();
            sb.append("ClaimsDesk Portfolio Summary\n");
            sb.append("============================\n");
            for (ClaimStatus st : ClaimStatus.values()) {
                sb.append(String.format("%-12s : %3d claims | $%s\n",
                        st, s.getCountByStatus().get(st), s.getPayoutByStatus().get(st)));
            }
            sb.append("\nHigh-Value Pending (> $10,000): ").append(s.getHighValuePendingCount()).append("\n");
            sb.append("Total Net Payout Portfolio   : $").append(s.getTotalNetPayout()).append("\n");
            dashboardArea.setText(sb.toString());
        } catch (Exception ignored) {}
    }
}
