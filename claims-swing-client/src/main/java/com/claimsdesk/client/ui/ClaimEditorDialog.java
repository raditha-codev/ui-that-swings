package com.claimsdesk.client.ui;

import com.claimsdesk.client.ObjectStreamClient;
import com.claimsdesk.protocol.*;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class ClaimEditorDialog extends JDialog {
    private final ObjectStreamClient client;
    private final Claim original;
    private final JComboBox<PolicyHolder> policyCombo;
    private final JTextField incidentDateField;
    private final JTextField diagnosisField;
    private final JTextField providerField;
    private final JTextField summaryField;
    private final DefaultTableModel lineItemModel;
    private final JTable lineItemTable;
    private final JLabel totalsLabel = new JLabel("Net Payout: $0.00");

    private boolean dirty = false;
    private Claim savedClaim;

    public ClaimEditorDialog(Frame owner, ObjectStreamClient client, Claim claim, List<PolicyHolder> policyHolders) {
        super(owner, claim == null ? "New Claim" : "Edit Claim " + claim.getClaimNumber(), true);
        this.client = client;
        this.original = claim;
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                confirmClose();
            }
        });

        policyCombo = new JComboBox<>(policyHolders.toArray(new PolicyHolder[0]));
        incidentDateField = new JTextField(claim != null ? claim.getIncidentDate().toString() : LocalDate.now().toString(), 12);
        diagnosisField = new JTextField(claim != null ? claim.getDiagnosisCode() : "ICD-", 12);
        providerField = new JTextField(claim != null ? claim.getProviderName() : "", 24);
        summaryField = new JTextField(claim != null ? claim.getSummary() : "", 30);

        if (claim != null && claim.getPolicyHolder() != null) {
            for (int i = 0; i < policyCombo.getItemCount(); i++) {
                if (policyCombo.getItemAt(i).getId().equals(claim.getPolicyHolder().getId())) {
                    policyCombo.setSelectedIndex(i);
                    break;
                }
            }
        }

        lineItemModel = new DefaultTableModel(
                new Object[]{"Code", "Description", "Billed", "Allowed", "Deductible", "Approved", "Rejection Reason"}, 0) {
            @Override
            public Class<?> getColumnClass(int col) {
                return col == 5 ? Boolean.class : String.class;
            }
        };
        if (claim != null && claim.getLineItems() != null) {
            for (ClaimLineItem li : claim.getLineItems()) {
                lineItemModel.addRow(new Object[]{
                        li.getProcedureCode(), li.getDescription(),
                        li.getBilledAmount().toPlainString(), li.getAllowedAmount().toPlainString(),
                        li.getDeductibleApplied().toPlainString(), li.isApproved(),
                        li.getRejectionReason() != null ? li.getRejectionReason() : ""
                });
            }
        }
        lineItemTable = new JTable(lineItemModel);
        lineItemModel.addTableModelListener(e -> {
            dirty = true;
            updateLiveTotals();
        });
        policyCombo.addActionListener(e -> {
            dirty = true;
            updateLiveTotals();
        });

        JPanel form = new JPanel(new GridLayout(5, 2, 6, 6));
        form.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));
        form.add(new JLabel("Policyholder:")); form.add(policyCombo);
        form.add(new JLabel("Incident Date (YYYY-MM-DD):")); form.add(incidentDateField);
        form.add(new JLabel("Diagnosis Code:")); form.add(diagnosisField);
        form.add(new JLabel("Provider Name:")); form.add(providerField);
        form.add(new JLabel("Summary:")); form.add(summaryField);

        JButton addLineBtn = new JButton("+ Add Line Item");
        JButton removeLineBtn = new JButton("- Remove Selected");
        addLineBtn.addActionListener(e -> {
            lineItemModel.addRow(new Object[]{"CPT-99213", "Office visit", "250.00", "200.00", "0.00", Boolean.TRUE, ""});
            dirty = true;
        });
        removeLineBtn.addActionListener(e -> {
            int row = lineItemTable.getSelectedRow();
            if (row >= 0) {
                lineItemModel.removeRow(row);
                dirty = true;
            }
        });

        JPanel tableControls = new JPanel(new BorderLayout());
        JPanel leftBtns = new JPanel(new FlowLayout(FlowLayout.LEFT));
        leftBtns.add(addLineBtn);
        leftBtns.add(removeLineBtn);
        tableControls.add(leftBtns, BorderLayout.WEST);
        totalsLabel.setFont(totalsLabel.getFont().deriveFont(Font.BOLD));
        tableControls.add(totalsLabel, BorderLayout.EAST);

        JPanel center = new JPanel(new BorderLayout(6, 6));
        center.setBorder(BorderFactory.createEmptyBorder(0, 12, 8, 12));
        center.add(new JScrollPane(lineItemTable), BorderLayout.CENTER);
        center.add(tableControls, BorderLayout.SOUTH);

        JButton saveBtn = new JButton("Save Claim");
        JButton cancelBtn = new JButton("Cancel");
        saveBtn.addActionListener(e -> doSave());
        cancelBtn.addActionListener(e -> confirmClose());
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        footer.add(cancelBtn);
        footer.add(saveBtn);

        setLayout(new BorderLayout(8, 8));
        add(form, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);

        updateLiveTotals();
        setSize(760, 480);
        setLocationRelativeTo(owner);
    }

    private void updateLiveTotals() {
        try {
            Claim draft = buildDraftClaim();
            totalsLabel.setText(String.format("Billed: $%s | Allowed: $%s | Est. Net Payout: $%s%s",
                    draft.getCachedTotalBilled(), draft.getCachedTotalAllowed(), draft.getCachedNetPayout(),
                    draft.requiresSupervisorApproval() ? " [SUPERVISOR REQUIRED]" : ""));
        } catch (Exception ignored) {
            totalsLabel.setText("Invalid numeric value in line items");
        }
    }

    private Claim buildDraftClaim() {
        Claim c = new Claim();
        if (original != null) {
            c.setId(original.getId());
            c.setClaimNumber(original.getClaimNumber());
            c.setStatus(original.getStatus());
            c.setVersion(original.getVersion());
            c.setAssignedAdjuster(original.getAssignedAdjuster());
        }
        c.setPolicyHolder((PolicyHolder) policyCombo.getSelectedItem());
        c.setIncidentDate(LocalDate.parse(incidentDateField.getText().trim()));
        c.setDiagnosisCode(diagnosisField.getText().trim());
        c.setProviderName(providerField.getText().trim());
        c.setSummary(summaryField.getText().trim());

        List<ClaimLineItem> items = new ArrayList<>();
        for (int r = 0; r < lineItemModel.getRowCount(); r++) {
            items.add(new ClaimLineItem(
                    null,
                    String.valueOf(lineItemModel.getValueAt(r, 0)),
                    String.valueOf(lineItemModel.getValueAt(r, 1)),
                    new BigDecimal(String.valueOf(lineItemModel.getValueAt(r, 2))),
                    new BigDecimal(String.valueOf(lineItemModel.getValueAt(r, 3))),
                    new BigDecimal(String.valueOf(lineItemModel.getValueAt(r, 4))),
                    Boolean.TRUE.equals(lineItemModel.getValueAt(r, 5)),
                    String.valueOf(lineItemModel.getValueAt(r, 6))
            ));
        }
        c.setLineItems(items);
        c.recomputeDerivedTotals();
        return c;
    }

    private String validateLineItems(List<ClaimLineItem> items) {
        for (int i = 0; i < items.size(); i++) {
            ClaimLineItem li = items.get(i);
            int rowNum = i + 1;
            if (li.getProcedureCode() == null || li.getProcedureCode().isBlank()) {
                return "Row " + rowNum + ": procedure code is required.";
            }
            if (li.getBilledAmount().compareTo(BigDecimal.ZERO) < 0
                    || li.getAllowedAmount().compareTo(BigDecimal.ZERO) < 0
                    || li.getDeductibleApplied().compareTo(BigDecimal.ZERO) < 0) {
                return "Row " + rowNum + " (" + li.getProcedureCode() + "): amounts cannot be negative.";
            }
            if (li.getAllowedAmount().compareTo(li.getBilledAmount()) > 0) {
                return "Row " + rowNum + " (" + li.getProcedureCode() + "): allowed amount cannot exceed billed amount.";
            }
            if ("CPT-99999".equalsIgnoreCase(li.getProcedureCode().trim()) && li.isApproved()) {
                return "Row " + rowNum + ": CPT-99999 (non-covered luxury/suite upgrade) cannot be marked approved.";
            }
            if (!li.isApproved() && (li.getRejectionReason() == null || li.getRejectionReason().isBlank())) {
                return "Row " + rowNum + " (" + li.getProcedureCode() + "): rejected line items require a rejection reason.";
            }
        }
        return null;
    }

    private void doSave() {
        try {
            if (lineItemTable.isEditing()) {
                lineItemTable.getCellEditor().stopCellEditing();
            }
            Claim draft = buildDraftClaim();
            String clientError = validateLineItems(draft.getLineItems());
            if (clientError != null) {
                JOptionPane.showMessageDialog(this, clientError, "Line Item Validation", JOptionPane.WARNING_MESSAGE);
                return;
            }
            this.savedClaim = client.saveClaim(draft);
            this.dirty = false;
            dispose();
        } catch (ObjectStreamClient.ClientProtocolException ex) {
            String title = ex.getErrorCode() == ErrorCode.OPTIMISTIC_LOCK_CONFLICT
                    ? "Concurrent Modification Conflict" : "Validation Error";
            JOptionPane.showMessageDialog(this, ex.getMessage(), title, JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Save failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void confirmClose() {
        if (dirty) {
            int ans = JOptionPane.showConfirmDialog(this, "Discard unsaved changes?", "Unsaved Changes",
                    JOptionPane.YES_NO_OPTION);
            if (ans != JOptionPane.YES_OPTION) return;
        }
        dispose();
    }

    public Claim getSavedClaim() { return savedClaim; }
}
