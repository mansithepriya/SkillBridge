package com.skillbridge.controller;

import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.service.AppContext;
import com.skillbridge.service.AppEventBus;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Consumer;

/**
 * Student home dashboard displaying KPIs, best-matching open projects, and actionable invitations.
 */
public class DashboardController {

    private final AppContext context;
    private final Consumer<String> navigator;

    private Label skillsCountLbl;
    private Label projectsCountLbl;
    private Label pendingInvitesLbl;
    private Label topMatchLbl;
    private Label welcomeLbl;
    private TableView<MatchResult> recommendedTable;
    private TableView<TeamInvitation> pendingTable;

    public DashboardController(AppContext context, Consumer<String> navigator) {
        this.context = context;
        this.navigator = navigator;
        this.context.getEventBus().subscribe(event -> {
            if (event == AppEventBus.EventType.SESSION_CHANGED
                    || event == AppEventBus.EventType.PROFILE_UPDATED
                    || event == AppEventBus.EventType.PROJECTS_UPDATED
                    || event == AppEventBus.EventType.INVITATIONS_UPDATED) {
                refresh();
            }
        });
    }

    public Parent createView() {
        VBox root = new VBox(18);
        root.setPadding(new Insets(24));

        welcomeLbl = new Label("Dashboard");
        welcomeLbl.getStyleClass().add("page-title");
        Label subtitle = new Label("Live overview of your skill readiness, project matches, and team invitations.");
        subtitle.getStyleClass().add("muted-text");

        skillsCountLbl = new Label("0");
        projectsCountLbl = new Label("0");
        pendingInvitesLbl = new Label("0");
        topMatchLbl = new Label("0%");

        HBox kpiRow = new HBox(14,
                kpiCard("My Skills", skillsCountLbl, "Add / Edit Skills", "PROFILE"),
                kpiCard("Active Projects", projectsCountLbl, "Browse Projects", "PROJECTS"),
                kpiCard("Pending Invites", pendingInvitesLbl, "Open Invitations", "INVITATIONS"),
                kpiCard("Best Project Fit", topMatchLbl, "Analyze Gaps", "GAPS")
        );

        recommendedTable = buildRecommendedProjectsTable();
        VBox recCard = new VBox(10, sectionHeader("Top Recommended Open Projects For You"), recommendedTable);
        recCard.getStyleClass().add("card");
        VBox.setVgrow(recommendedTable, Priority.ALWAYS);

        pendingTable = buildPendingInvitationsTable();
        VBox invCard = new VBox(10, sectionHeader("Pending Team Invitations"), pendingTable);
        invCard.getStyleClass().add("card");
        invCard.setPrefHeight(230);

        VBox.setVgrow(recCard, Priority.ALWAYS);
        root.getChildren().addAll(new VBox(2, welcomeLbl, subtitle), kpiRow, recCard, invCard);
        refresh();
        return root;
    }

    private VBox kpiCard(String title, Label valueLabel, String linkText, String targetRoute) {
        valueLabel.getStyleClass().add("kpi-value");
        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("kpi-label");
        Button action = new Button(linkText);
        action.getStyleClass().add("secondary-button");
        action.setOnAction(e -> navigator.accept(targetRoute));

        VBox card = new VBox(8, titleLbl, valueLabel, action);
        card.getStyleClass().add("kpi-card");
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private Label sectionHeader(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("section-title");
        return l;
    }

    private TableView<MatchResult> buildRecommendedProjectsTable() {
        TableView<MatchResult> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<MatchResult, String> titleCol = new TableColumn<>("Project");
        titleCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProject().getTitle()));

        TableColumn<MatchResult, String> catCol = new TableColumn<>("Category");
        catCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProject().getCategory()));

        TableColumn<MatchResult, String> scoreCol = new TableColumn<>("Weighted Match");
        scoreCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.1f%%", c.getValue().getWeightedScorePercent())));

        TableColumn<MatchResult, String> explanationCol = new TableColumn<>("Match Explanation");
        explanationCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getExplanationSummary()));

        table.getColumns().addAll(titleCol, catCol, scoreCol, explanationCol);
        return table;
    }

    private TableView<TeamInvitation> buildPendingInvitationsTable() {
        TableView<TeamInvitation> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<TeamInvitation, String> projCol = new TableColumn<>("Project");
        projCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProjectTitle()));

        TableColumn<TeamInvitation, String> senderCol = new TableColumn<>("Invited By");
        senderCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSenderName()));

        TableColumn<TeamInvitation, String> roleCol = new TableColumn<>("Role");
        roleCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProposedRole()));

        TableColumn<TeamInvitation, String> scoreCol = new TableColumn<>("Fit Score");
        scoreCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.1f%%", c.getValue().getMatchScoreSnapshot())));

        TableColumn<TeamInvitation, Void> actionCol = new TableColumn<>("Decision");
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button acceptBtn = new Button("Accept");
            private final Button rejectBtn = new Button("Decline");
            private final HBox box = new HBox(6, acceptBtn, rejectBtn);

            {
                acceptBtn.getStyleClass().add("success-button");
                rejectBtn.getStyleClass().add("danger-button");
                acceptBtn.setOnAction(e -> handleDecision(getTableView().getItems().get(getIndex()), true));
                rejectBtn.setOnAction(e -> handleDecision(getTableView().getItems().get(getIndex()), false));
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });

        table.getColumns().addAll(projCol, senderCol, roleCol, scoreCol, actionCol);
        return table;
    }

    private void handleDecision(TeamInvitation inv, boolean accept) {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null || inv == null) return;
        try {
            if (accept) {
                context.getInvitationService().acceptInvitation(inv.getId(), current.getId());
            } else {
                context.getInvitationService().rejectInvitation(inv.getId(), current.getId());
            }
            context.getEventBus().publish(AppEventBus.EventType.INVITATIONS_UPDATED);
            context.getEventBus().publish(AppEventBus.EventType.PROJECTS_UPDATED);
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
        }
    }

    public void refresh() {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null || recommendedTable == null) {
            return;
        }
        try {
            Student fresh = context.getStudentService().reloadStudent(current.getId());
            welcomeLbl.setText("Welcome, " + fresh.getFullName());

            List<StudentSkill> mySkills = fresh.getSkills();
            skillsCountLbl.setText(String.valueOf(mySkills.size()));

            List<Project> allProjects = context.getProjectService().listAllProjects();
            long activeCount = allProjects.stream().filter(p -> p.hasMember(fresh.getId())).count();
            projectsCountLbl.setText(String.valueOf(activeCount));

            List<Project> discoverable = allProjects.stream()
                    .filter(p -> p.getStatus() == Project.ProjectStatus.OPEN && !p.hasMember(fresh.getId()))
                    .toList();
            List<MatchResult> matches = context.getMatchingService().rankProjectsForStudent(fresh, discoverable);
            recommendedTable.setItems(FXCollections.observableArrayList(matches));

            double bestScore = matches.isEmpty() ? 0.0 : matches.get(0).getWeightedScorePercent();
            topMatchLbl.setText(String.format("%.1f%%", bestScore));

            List<TeamInvitation> pending = context.getInvitationService().getIncomingInvitations(fresh.getId()).stream()
                    .filter(i -> i.getStatus() == TeamInvitation.InvitationStatus.PENDING)
                    .toList();
            pendingInvitesLbl.setText(String.valueOf(pending.size()));
            pendingTable.setItems(FXCollections.observableArrayList(pending));
        } catch (Exception ex) {
            welcomeLbl.setText("Dashboard (Refresh Error)");
        }
    }
}
