package com.skillbridge.controller;

import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.SkillMatchDetail;
import com.skillbridge.model.Student;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.model.TeamPickStep;
import com.skillbridge.model.TeamRecommendation;
import com.skillbridge.service.AppContext;
import com.skillbridge.service.AppEventBus;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Provides weighted candidate ranking with per-skill explanations,
 * Greedy Team Formation recommendations, and persistent database-backed invitation controls.
 */
public class MatchingController {

    private final AppContext context;

    private ComboBox<Project> projectCombo;
    private TableView<MatchResult> candidatesTable;
    private TextArea explanationArea;
    private TableView<SkillMatchDetail> breakdownTable;

    private Label greedySummaryLabel;
    private Label greedyUncoveredLabel;
    private Button inviteAllBtn;
    private TableView<TeamPickStep> greedyTable;
    private TeamRecommendation lastRecommendation;

    private HBox toastBanner;
    private Label toastLabel;
    private PauseTransition toastTimer;

    private final Map<Long, TeamInvitation> latestInvitationsByRecipient = new HashMap<>();
    private final Set<Long> sendingRecipientIds = new HashSet<>();
    private boolean batchSending = false;

    public MatchingController(AppContext context) {
        this.context = context;
        this.context.getEventBus().subscribe(event -> {
            if (event == AppEventBus.EventType.SESSION_CHANGED
                    || event == AppEventBus.EventType.PROJECTS_UPDATED
                    || event == AppEventBus.EventType.PROFILE_UPDATED
                    || event == AppEventBus.EventType.INVITATIONS_UPDATED) {
                refresh();
            }
        });
    }

    public Parent createView() {
        VBox content = new VBox(14);
        content.setPadding(new Insets(24));

        Label title = new Label("Weighted Matching & Greedy Team Formation");
        title.getStyleClass().add("page-title");

        projectCombo = new ComboBox<>();
        projectCombo.setPrefWidth(360);
        projectCombo.valueProperty().addListener((obs, o, n) -> evaluateSelectedProject());

        Button runBtn = new Button("Recompute Matches & Greedy Team");
        runBtn.getStyleClass().add("primary-button");
        runBtn.setOnAction(e -> evaluateSelectedProject());

        HBox selectorBar = new HBox(10, new Label("Target Project:"), projectCombo, runBtn);
        selectorBar.setAlignment(Pos.CENTER_LEFT);

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        tabs.getTabs().addAll(
                new Tab("Candidate Ranking & Explanations", buildCandidateRankingTab()),
                new Tab("Greedy Team Formation", buildGreedyTeamTab())
        );

        content.getChildren().addAll(title, selectorBar, tabs);

        toastBanner = buildToastBanner();
        StackPane rootStack = new StackPane(content, toastBanner);
        StackPane.setAlignment(toastBanner, Pos.TOP_RIGHT);
        StackPane.setMargin(toastBanner, new Insets(18, 24, 0, 0));

        refresh();
        return rootStack;
    }

    private HBox buildToastBanner() {
        toastLabel = new Label();
        toastLabel.setWrapText(true);
        toastLabel.setMaxWidth(380);
        toastLabel.setStyle("-fx-font-weight: 600; -fx-font-size: 13px;");

        Button closeBtn = new Button("×");
        closeBtn.setStyle("-fx-background-color: transparent; -fx-font-weight: bold; -fx-cursor: hand; -fx-padding: 0 4;");
        closeBtn.setOnAction(e -> hideToast());

        HBox banner = new HBox(10, toastLabel, closeBtn);
        banner.setAlignment(Pos.CENTER_LEFT);
        banner.setMaxHeight(HBox.USE_PREF_SIZE);
        banner.setMaxWidth(440);
        banner.setVisible(false);
        banner.setManaged(false);
        return banner;
    }

    private void showToast(String message, boolean success) {
        if (toastBanner == null) return;
        Runnable showAction = () -> {
            toastLabel.setText(message);
            toastBanner.getStyleClass().removeAll("toast-success", "toast-error");
            toastBanner.getStyleClass().add(success ? "toast-success" : "toast-error");
            toastBanner.setManaged(true);
            toastBanner.setVisible(true);
            toastBanner.toFront();

            if (toastTimer != null) {
                toastTimer.stop();
            }
            toastTimer = new PauseTransition(Duration.seconds(4.5));
            toastTimer.setOnFinished(e -> hideToast());
            toastTimer.play();
        };
        if (Platform.isFxApplicationThread()) {
            showAction.run();
        } else {
            Platform.runLater(showAction);
        }
    }

    private void hideToast() {
        if (toastBanner != null) {
            toastBanner.setVisible(false);
            toastBanner.setManaged(false);
        }
    }

    private Parent buildCandidateRankingTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14, 0, 0, 0));

        candidatesTable = new TableView<>();
        candidatesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        VBox.setVgrow(candidatesTable, Priority.ALWAYS);

        TableColumn<MatchResult, String> nameCol = new TableColumn<>("Candidate");
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStudent().getFullName()));

        TableColumn<MatchResult, String> deptCol = new TableColumn<>("Dept / Year");
        deptCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getStudent().getDepartment() + " (Y" + c.getValue().getStudent().getAcademicYear() + ")"));

        TableColumn<MatchResult, String> scoreCol = new TableColumn<>("Weighted Score");
        scoreCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.1f%%", c.getValue().getWeightedScorePercent())));

        TableColumn<MatchResult, String> mandCol = new TableColumn<>("Mandatory");
        mandCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getMandatoryMet() + "/" + c.getValue().getMandatoryTotal()));

        TableColumn<MatchResult, String> summaryCol = new TableColumn<>("Match Explanation");
        summaryCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getExplanationSummary()));

        TableColumn<MatchResult, MatchResult> inviteCol = new TableColumn<>("Invite");
        inviteCol.setMinWidth(155);
        inviteCol.setCellValueFactory(param -> new ReadOnlyObjectWrapper<>(param.getValue()));
        inviteCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(MatchResult item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                setGraphic(createInviteCellGraphic(item.getStudent(), item.getWeightedScorePercent()));
            }
        });

        candidatesTable.getColumns().addAll(nameCol, deptCol, scoreCol, mandCol, summaryCol, inviteCol);
        candidatesTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> showCandidateBreakdown(n));

        explanationArea = new TextArea();
        explanationArea.setEditable(false);
        explanationArea.setWrapText(true);
        explanationArea.setPrefRowCount(2);

        breakdownTable = new TableView<>();
        breakdownTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        breakdownTable.setPrefHeight(180);

        TableColumn<SkillMatchDetail, String> skCol = new TableColumn<>("Required Skill");
        skCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().skill().getName()));

        TableColumn<SkillMatchDetail, String> stCol = new TableColumn<>("Candidate Lv");
        stCol.setCellValueFactory(c -> new SimpleStringProperty("Lv " + c.getValue().studentLevel()));

        TableColumn<SkillMatchDetail, String> reqCol = new TableColumn<>("Required Lv");
        reqCol.setCellValueFactory(c -> new SimpleStringProperty("Lv " + c.getValue().requiredLevel()));

        TableColumn<SkillMatchDetail, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().statusLabel()));

        TableColumn<SkillMatchDetail, String> wtCol = new TableColumn<>("Weight");
        wtCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.1f%s",
                c.getValue().weight(), c.getValue().mandatory() ? " (Mandatory)" : "")));

        TableColumn<SkillMatchDetail, String> contribCol = new TableColumn<>("Satisfaction");
        contribCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.0f%%", c.getValue().satisfactionRatio() * 100.0)));

        breakdownTable.getColumns().addAll(skCol, stCol, reqCol, statusCol, wtCol, contribCol);

        VBox detailCard = new VBox(8, new Label("Per-Skill Match Breakdown"), explanationArea, breakdownTable);
        detailCard.getStyleClass().add("card");

        box.getChildren().addAll(candidatesTable, detailCard);
        return box;
    }

    private Parent buildGreedyTeamTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14, 0, 0, 0));

        greedySummaryLabel = new Label("Select a project to compute greedy optimal team formation.");
        greedySummaryLabel.getStyleClass().add("section-title");
        greedySummaryLabel.setWrapText(true);

        greedyUncoveredLabel = new Label();
        greedyUncoveredLabel.getStyleClass().add("muted-text");
        greedyUncoveredLabel.setWrapText(true);

        inviteAllBtn = new Button("Invite All Recommended Teammates");
        inviteAllBtn.getStyleClass().add("invite-btn-default");
        inviteAllBtn.setOnAction(e -> inviteAllRecommended());

        HBox headerRow = new HBox(12, new VBox(4, greedySummaryLabel, greedyUncoveredLabel), inviteAllBtn);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(headerRow.getChildren().get(0), Priority.ALWAYS);

        greedyTable = new TableView<>();
        greedyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        VBox.setVgrow(greedyTable, Priority.ALWAYS);

        TableColumn<TeamPickStep, String> stepCol = new TableColumn<>("Step");
        stepCol.setCellValueFactory(c -> new SimpleStringProperty("#" + c.getValue().stepNumber()));

        TableColumn<TeamPickStep, String> nameCol = new TableColumn<>("Selected Teammate");
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().selectedStudent().getFullName()));

        TableColumn<TeamPickStep, String> fitCol = new TableColumn<>("Individual Fit");
        fitCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.1f%%", c.getValue().individualMatchPercent())));

        TableColumn<TeamPickStep, String> gainCol = new TableColumn<>("Marginal Gain");
        gainCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("+%.1f%%", c.getValue().marginalCoverageGainPercent())));

        TableColumn<TeamPickStep, String> cumCol = new TableColumn<>("Team Coverage");
        cumCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.1f%%", c.getValue().cumulativeCoveragePercent())));

        TableColumn<TeamPickStep, String> rationaleCol = new TableColumn<>("Greedy Selection Rationale");
        rationaleCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().rationale()));

        TableColumn<TeamPickStep, TeamPickStep> inviteCol = new TableColumn<>("Action");
        inviteCol.setMinWidth(155);
        inviteCol.setCellValueFactory(param -> new ReadOnlyObjectWrapper<>(param.getValue()));
        inviteCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(TeamPickStep item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                setGraphic(createInviteCellGraphic(item.selectedStudent(), item.individualMatchPercent()));
            }
        });

        greedyTable.getColumns().addAll(stepCol, nameCol, fitCol, gainCol, cumCol, rationaleCol, inviteCol);

        VBox card = new VBox(12, headerRow, greedyTable);
        card.getStyleClass().add("card");
        VBox.setVgrow(card, Priority.ALWAYS);
        box.getChildren().add(card);
        return box;
    }

    private Node createInviteCellGraphic(Student candidate, double matchScore) {
        Project proj = projectCombo.getValue();
        Student current = context.getEventBus().getCurrentStudent();
        if (proj == null || current == null) {
            return null;
        }
        boolean isOwner = proj.getOwnerId() == current.getId();
        boolean isMember = proj.hasMember(candidate.getId());
        TeamInvitation latest = latestInvitationsByRecipient.get(candidate.getId());

        if (sendingRecipientIds.contains(candidate.getId())) {
            Button sendingBtn = new Button("Sending...");
            sendingBtn.getStyleClass().add("invite-btn-sending");
            sendingBtn.setDisable(true);
            return sendingBtn;
        }

        if (isMember || (latest != null && latest.getStatus() == TeamInvitation.InvitationStatus.ACCEPTED)) {
            Button joinedBtn = new Button("✓ Joined Team");
            joinedBtn.getStyleClass().add("invite-btn-joined");
            joinedBtn.setDisable(true);
            return joinedBtn;
        }

        if (latest != null && latest.getStatus() == TeamInvitation.InvitationStatus.PENDING) {
            Button invitedBtn = new Button("✓ Invited");
            invitedBtn.getStyleClass().add("invite-btn-sent");
            invitedBtn.setDisable(true);
            return invitedBtn;
        }

        if (latest != null && latest.getStatus() == TeamInvitation.InvitationStatus.REJECTED) {
            Label declinedPill = new Label("Declined");
            declinedPill.getStyleClass().add("declined-pill");
            if (isOwner && proj.getOpenSlots() > 0) {
                Button reinviteBtn = new Button("Re-invite");
                reinviteBtn.getStyleClass().add("invite-btn-default");
                reinviteBtn.setOnAction(e -> openInviteDialog(candidate, matchScore));
                HBox box = new HBox(6, declinedPill, reinviteBtn);
                box.setAlignment(Pos.CENTER_LEFT);
                return box;
            }
            return declinedPill;
        }

        if (!isOwner) {
            return null;
        }

        Button inviteBtn = new Button("Invite");
        inviteBtn.getStyleClass().add("invite-btn-default");
        inviteBtn.setDisable(proj.getOpenSlots() <= 0);
        inviteBtn.setOnAction(e -> openInviteDialog(candidate, matchScore));
        return inviteBtn;
    }

    private void reloadProjectInvitations(Project project) {
        latestInvitationsByRecipient.clear();
        if (project == null) {
            return;
        }
        List<TeamInvitation> projectInvites = context.getInvitationService().getProjectInvitations(project.getId());
        for (TeamInvitation inv : projectInvites) {
            long recipientId = inv.getRecipientId();
            TeamInvitation existing = latestInvitationsByRecipient.get(recipientId);
            if (existing == null) {
                latestInvitationsByRecipient.put(recipientId, inv);
            } else if (inv.getStatus() == TeamInvitation.InvitationStatus.ACCEPTED) {
                latestInvitationsByRecipient.put(recipientId, inv);
            } else if (inv.getStatus() == TeamInvitation.InvitationStatus.PENDING
                    && existing.getStatus() != TeamInvitation.InvitationStatus.ACCEPTED) {
                latestInvitationsByRecipient.put(recipientId, inv);
            }
        }
    }

    private void evaluateSelectedProject() {
        Project project = projectCombo.getValue();
        if (project == null) {
            latestInvitationsByRecipient.clear();
            candidatesTable.getItems().clear();
            greedyTable.getItems().clear();
            updateInviteAllButtonState();
            return;
        }
        try {
            reloadProjectInvitations(project);

            List<Student> allStudents = context.getStudentService().listAllStudents();
            List<MatchResult> ranked = context.getMatchingService().rankAllNonOwnerCandidates(project, allStudents);
            candidatesTable.setItems(FXCollections.observableArrayList(ranked));
            candidatesTable.refresh();
            if (!ranked.isEmpty()) {
                candidatesTable.getSelectionModel().select(0);
                showCandidateBreakdown(ranked.get(0));
            } else {
                showCandidateBreakdown(null);
            }

            lastRecommendation = context.getMatchingService().recommendOptimalTeam(project, allStudents);
            greedySummaryLabel.setText(String.format(
                    "Initial Team Coverage: %.1f%%  ->  Recommended Team Coverage: %.1f%% (%d slots filled)",
                    lastRecommendation.initialTeamCoveragePercent(),
                    lastRecommendation.finalTeamCoveragePercent(),
                    lastRecommendation.steps().size()
            ));
            greedyUncoveredLabel.setText(lastRecommendation.remainingUncoveredSkills().isEmpty()
                    ? "All project skill requirements are fully covered by this recommended team!"
                    : "Remaining uncovered gaps: " + String.join(", ", lastRecommendation.remainingUncoveredSkills()));
            greedyTable.setItems(FXCollections.observableArrayList(lastRecommendation.steps()));
            greedyTable.refresh();
            updateInviteAllButtonState();
        } catch (Exception ex) {
            showToast("Failed to load project matching data: " + ex.getMessage(), false);
        }
    }

    private void updateInviteAllButtonState() {
        if (inviteAllBtn == null) return;
        Project proj = projectCombo.getValue();
        Student current = context.getEventBus().getCurrentStudent();
        boolean isOwner = proj != null && current != null && proj.getOwnerId() == current.getId();
        boolean hasEligible = lastRecommendation != null && lastRecommendation.steps().stream()
                .anyMatch(s -> isEligibleToInviteNow(proj, s.selectedStudent()));

        if (batchSending) {
            inviteAllBtn.setText("Sending...");
            inviteAllBtn.setDisable(true);
        } else {
            inviteAllBtn.setText("Invite All Recommended Teammates");
            inviteAllBtn.setDisable(!isOwner || !hasEligible || proj.getOpenSlots() <= 0);
        }
    }

    private boolean isEligibleToInviteNow(Project project, Student candidate) {
        if (project == null || candidate == null || project.hasMember(candidate.getId())) {
            return false;
        }
        TeamInvitation existing = latestInvitationsByRecipient.get(candidate.getId());
        if (existing == null) {
            return true;
        }
        return existing.getStatus() != TeamInvitation.InvitationStatus.PENDING
                && existing.getStatus() != TeamInvitation.InvitationStatus.ACCEPTED;
    }

    private void showCandidateBreakdown(MatchResult result) {
        if (result == null) {
            explanationArea.clear();
            breakdownTable.getItems().clear();
            return;
        }
        explanationArea.setText(result.getExplanationSummary()
                + "\nMatched: " + result.getMatchedSkillsText()
                + "\nMissing: " + result.getMissingSkillsText());
        breakdownTable.setItems(FXCollections.observableArrayList(result.getDetails()));
    }

    private void openInviteDialog(Student recipient, double matchScore) {
        Project project = projectCombo.getValue();
        Student sender = context.getEventBus().getCurrentStudent();
        if (project == null || sender == null || recipient == null) return;

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Send Team Invitation");
        dialog.setHeaderText(String.format("Invite %s to %s (%.1f%% weighted fit)",
                recipient.getFullName(), project.getTitle(), matchScore));

        TextField roleField = new TextField(recipient.getPreferredRole());
        TextArea msgArea = new TextArea(String.format(
                "Hi %s, your skills scored %.1f%% fit for '%s'. Would you like to join our team as %s?",
                recipient.getFullName(), matchScore, project.getTitle(), recipient.getPreferredRole()));
        msgArea.setWrapText(true);
        msgArea.setPrefRowCount(3);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.addRow(0, new Label("Proposed Role:"), roleField);
        grid.addRow(1, new Label("Message:"), msgArea);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dialog.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.OK) {
                sendSingleInvitationAsync(project, sender, recipient, roleField.getText(), msgArea.getText(), matchScore);
            }
        });
    }

    void sendSingleInvitationAsync(Project project, Student sender, Student recipient,
                                   String proposedRole, String message, double matchScore) {
        sendingRecipientIds.add(recipient.getId());
        candidatesTable.refresh();
        greedyTable.refresh();

        CompletableFuture.supplyAsync(() -> context.getInvitationService().sendInvitation(
                project, sender, recipient, proposedRole, message, matchScore))
                .whenComplete((created, error) -> Platform.runLater(() -> {
                    sendingRecipientIds.remove(recipient.getId());
                    if (error != null) {
                        Throwable cause = error.getCause() != null ? error.getCause() : error;
                        reloadProjectInvitations(projectCombo.getValue());
                        candidatesTable.refresh();
                        greedyTable.refresh();
                        showToast("Invitation failed for " + recipient.getFullName() + ": " + cause.getMessage(), false);
                    } else {
                        reloadProjectInvitations(projectCombo.getValue());
                        context.getEventBus().publish(AppEventBus.EventType.INVITATIONS_UPDATED);
                        candidatesTable.refresh();
                        greedyTable.refresh();
                        updateInviteAllButtonState();
                        showToast("Invitation sent successfully to " + recipient.getFullName() + "!", true);
                    }
                }));
    }

    private void inviteAllRecommended() {
        Project project = projectCombo.getValue();
        Student sender = context.getEventBus().getCurrentStudent();
        if (project == null || sender == null || lastRecommendation == null || lastRecommendation.steps().isEmpty()) {
            return;
        }
        if (project.getOwnerId() != sender.getId()) {
            showToast("Only the project owner can send invitations.", false);
            return;
        }

        reloadProjectInvitations(project);
        List<TeamPickStep> toInvite = new ArrayList<>();
        List<String> alreadyHandled = new ArrayList<>();
        for (TeamPickStep step : lastRecommendation.steps()) {
            if (isEligibleToInviteNow(project, step.selectedStudent())) {
                toInvite.add(step);
            } else {
                alreadyHandled.add(step.selectedStudent().getFullName());
            }
        }

        if (toInvite.isEmpty()) {
            showToast("All recommended teammates have already been invited or joined.", false);
            return;
        }

        StringBuilder confirmMsg = new StringBuilder("Send team invitations to the following recommended candidates?\n\n");
        for (TeamPickStep step : toInvite) {
            confirmMsg.append(String.format("• %s — %s (%.1f%% fit, +%.1f%% team coverage)\n",
                    step.selectedStudent().getFullName(),
                    step.selectedStudent().getPreferredRole(),
                    step.individualMatchPercent(),
                    step.marginalCoverageGainPercent()));
        }
        if (!alreadyHandled.isEmpty()) {
            confirmMsg.append("\nAlready invited / on team (skipped): ").append(String.join(", ", alreadyHandled));
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Confirm Team Invitations");
        confirm.setHeaderText("Invite " + toInvite.size() + " Recommended Teammate(s) to " + project.getTitle());
        confirm.setContentText(confirmMsg.toString());
        ButtonType sendType = new ButtonType("Send Invitations", ButtonBar.ButtonData.OK_DONE);
        confirm.getButtonTypes().setAll(sendType, ButtonType.CANCEL);

        confirm.showAndWait().ifPresent(choice -> {
            if (choice == sendType) {
                executeBatchInvitationsAsync(project, sender, toInvite);
            }
        });
    }

    private void executeBatchInvitationsAsync(Project project, Student sender, List<TeamPickStep> steps) {
        batchSending = true;
        for (TeamPickStep step : steps) {
            sendingRecipientIds.add(step.selectedStudent().getId());
        }
        updateInviteAllButtonState();
        candidatesTable.refresh();
        greedyTable.refresh();

        CompletableFuture.supplyAsync(() -> {
            List<String> succeeded = new ArrayList<>();
            List<String> failed = new ArrayList<>();
            for (TeamPickStep step : steps) {
                Student candidate = step.selectedStudent();
                try {
                    context.getInvitationService().sendInvitation(
                            project, sender, candidate,
                            candidate.getPreferredRole(),
                            "Greedy Team Recommender Pick #" + step.stepNumber() + ": " + step.rationale(),
                            step.individualMatchPercent()
                    );
                    succeeded.add(candidate.getFullName());
                } catch (Exception ex) {
                    failed.add(candidate.getFullName() + ": " + ex.getMessage());
                }
            }
            return new BatchInviteOutcome(succeeded, failed);
        }).whenComplete((outcome, error) -> Platform.runLater(() -> {
            batchSending = false;
            for (TeamPickStep step : steps) {
                sendingRecipientIds.remove(step.selectedStudent().getId());
            }
            reloadProjectInvitations(projectCombo.getValue());
            context.getEventBus().publish(AppEventBus.EventType.INVITATIONS_UPDATED);
            candidatesTable.refresh();
            greedyTable.refresh();
            updateInviteAllButtonState();

            if (error != null) {
                Throwable cause = error.getCause() != null ? error.getCause() : error;
                showToast("Batch invitation failed: " + cause.getMessage(), false);
                return;
            }

            if (outcome.failed().isEmpty()) {
                showToast("Invitations sent successfully to " + String.join(", ", outcome.succeeded()) + "!", true);
            } else if (outcome.succeeded().isEmpty()) {
                showToast("No invitations were sent. All failed.", false);
            } else {
                showToast(String.format("Sent %d invitation(s); %d failed.",
                        outcome.succeeded().size(), outcome.failed().size()), false);
            }

            StringBuilder summary = new StringBuilder();
            summary.append("Successful (").append(outcome.succeeded().size()).append("):\n");
            summary.append(outcome.succeeded().isEmpty() ? "  • None\n"
                    : "  • " + String.join("\n  • ", outcome.succeeded()) + "\n");
            summary.append("\nFailed (").append(outcome.failed().size()).append("):\n");
            summary.append(outcome.failed().isEmpty() ? "  • None"
                    : "  • " + String.join("\n  • ", outcome.failed()));

            Alert resultAlert = new Alert(outcome.failed().isEmpty()
                    ? Alert.AlertType.INFORMATION : Alert.AlertType.WARNING);
            resultAlert.setTitle("Batch Invitation Summary");
            resultAlert.setHeaderText(String.format("Sent %d of %d recommended invitation(s)",
                    outcome.succeeded().size(), steps.size()));
            resultAlert.setContentText(summary.toString());
            resultAlert.showAndWait();
        }));
    }

    public void refresh() {
        if (projectCombo == null) return;
        try {
            Project previous = projectCombo.getValue();
            List<Project> projects = context.getProjectService().listAllProjects();
            projectCombo.setItems(FXCollections.observableArrayList(projects));
            if (!projects.isEmpty()) {
                Student current = context.getEventBus().getCurrentStudent();
                Project toSelect = previous != null
                        ? projects.stream().filter(p -> p.getId() == previous.getId()).findFirst().orElse(projects.get(0))
                        : projects.stream()
                        .filter(p -> current != null && p.getOwnerId() == current.getId())
                        .findFirst()
                        .orElse(projects.get(0));
                projectCombo.setValue(toSelect);
                evaluateSelectedProject();
            }
        } catch (Exception ex) {
            showToast("Unable to refresh projects: " + ex.getMessage(), false);
        }
    }

    private record BatchInviteOutcome(List<String> succeeded, List<String> failed) {
    }
}
