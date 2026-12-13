package com.claimsdesk.client.ui;

import com.claimsdesk.client.ObjectStreamClient;
import com.claimsdesk.protocol.*;

import javax.swing.*;
import java.awt.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;

public class ApprovalDialog extends JDialog {
    private final ObjectStreamClient client;
    private final Claim claim;
    private final JComboBox<ClaimStatus> targetCombo;
    private final JTextArea noteArea = new JTextArea(4, 32);
    private Claim updatedClaim;

    public ApprovalDialog(Frame owner, ObjectStreamClient client, Claim claim) {
        super(owner, "Transition Claim " + claim.getClaimNumber(), true);
        this.client = client;
        this.claim = claim;

        Set<ClaimStatus> allowed = claim.getStatus().allowedTransitions();
        targetCombo = new JComboBox<>(allowed.toArray(new ClaimStatus[0]));

        JPanel top = new JPanel(new GridLayout(3, 1, 4, 4));
        top.setBorder(BorderFactory.createEmptyBorder(10, 12, 6, 12));
        top.add(new JLabel("Current Status: " + claim.getStatus() + " | Net Payout: $" + claim.getCachedNetPayout()));
        boolean needsSup = claim.requiresSupervisorApproval();
        boolean isAdjuster = client.getSession().getRole() != UserRole.SUPERVISOR;
        JLabel warn = new JLabel(needsSup && isAdjuster
                ? "Note: Payout > $10,000 requires SUPERVISOR role to approve."
                : "Select next workflow state and optional note (required for DENIED):");
        if (needsSup && isAdjuster) warn.setForeground(new Color(180, 60, 0));
        top.add(warn);
        top.add(targetCombo);

        JPanel center = new JPanel(new BorderLayout());
        center.setBorder(BorderFactory.createEmptyBorder(4, 12, 8, 12));
        center.add(new JLabel("Decision Note:"), BorderLayout.NORTH);
        center.add(new JScrollPane(noteArea), BorderLayout.CENTER);

        JButton applyBtn = new JButton("Apply Transition");
        JButton cancelBtn = new JButton("Cancel");
        applyBtn.addActionListener(e -> doApply());
        cancelBtn.addActionListener(e -> dispose());
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        footer.add(cancelBtn);
        footer.add(applyBtn);

        setLayout(new BorderLayout());
        add(top, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(owner);
    }

    private void doApply() {
        ClaimStatus target = (ClaimStatus) targetCombo.getSelectedItem();
        if (target == null) return;
        String note = noteArea.getText().trim();
        try {
            if (target == ClaimStatus.APPROVED) {
                List<ClaimDocument> docs = client.listDocuments(claim.getId());
                if (docs.isEmpty()) {
                    if (client.getSession().getRole() != UserRole.SUPERVISOR) {
                        JOptionPane.showMessageDialog(this,
                                "At least one supporting document must be attached before an adjuster can approve a claim.",
                                "Supporting Document Required", JOptionPane.WARNING_MESSAGE);
                        return;
                    }
                    if (note.isBlank()) {
                        JOptionPane.showMessageDialog(this,
                                "No supporting documents attached. Supervisors must enter an override note to approve.",
                                "Override Note Required", JOptionPane.WARNING_MESSAGE);
                        return;
                    }
                }
                PolicyHolder ph = claim.getPolicyHolder();
                if (ph != null && ph.getAnnualLimit() != null && ph.getAnnualLimit().compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal projectedUsed = ph.computeApprovedAndPaidTotal().add(claim.getCachedNetPayout());
                    BigDecimal utilPct = projectedUsed.multiply(new BigDecimal("100"))
                            .divide(ph.getAnnualLimit(), 1, RoundingMode.HALF_UP);
                    if (utilPct.compareTo(new BigDecimal("80.0")) >= 0
                            && projectedUsed.compareTo(ph.getAnnualLimit()) <= 0) {
                        int confirm = JOptionPane.showConfirmDialog(this,
                                "Approving this claim will bring policyholder " + ph.getPolicyNumber()
                                        + " to " + utilPct + "% of their annual limit ($" + projectedUsed
                                        + " / $" + ph.getAnnualLimit() + "). Proceed?",
                                "High Annual Limit Utilization", JOptionPane.YES_NO_OPTION);
                        if (confirm != JOptionPane.YES_OPTION) return;
                    }
                }
            }
            this.updatedClaim = client.transitionClaim(claim.getId(), claim.getVersion(), target, note);
            dispose();
        } catch (ObjectStreamClient.ClientProtocolException ex) {
            JOptionPane.showMessageDialog(this, "[" + ex.getErrorCode() + "] " + ex.getMessage(),
                    "Transition Rejected", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public Claim getUpdatedClaim() { return updatedClaim; }
}
