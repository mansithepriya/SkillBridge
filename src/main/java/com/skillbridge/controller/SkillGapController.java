package com.skillbridge.controller;

import com.skillbridge.model.Project;
import com.skillbridge.model.SkillGapItem;
import com.skillbridge.model.SkillGapReport;
import com.skillbridge.model.Student;
import com.skillbridge.service.AppContext;
import com.skillbridge.service.AppEventBus;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Displays prioritized skill gap reports for both personal readiness and collective project teams.
 */
public class SkillGapController {

    private final AppContext context;

    private ComboBox<Project> projectCombo;
    private RadioButton personalMode;
    private RadioButton teamMode;
    private Label scopeLabel;
    private Label summaryLabel;
    private ProgressBar readinessBar;
    private TableView<SkillGapItem> gapsTable;

    public SkillGapController(AppContext context) {
        this.context = context;
        this.context.getEventBus().subscribe(event -> {
            if (event == AppEventBus.EventType.SESSION_CHANGED
                    || event == AppEventBus.EventType.PROFILE_UPDATED
                    || event == AppEventBus.EventType.PROJECTS_UPDATED) {
                refresh();
            }
        });
    }

    public Parent createView() {
        VBox root = new VBox(14);
        root.setPadding(new Insets(24));

        Label title = new Label("Skill Gap Analysis");
        title.getStyleClass().add("page-title");

        projectCombo = new ComboBox<>();
        projectCombo.setPrefWidth(340);
        projectCombo.valueProperty().addListener((obs, o, n) -> analyze());

        ToggleGroup modeGroup = new ToggleGroup();
        personalMode = new RadioButton("My Personal Readiness Gap");
        personalMode.setToggleGroup(modeGroup);
        personalMode.setSelected(true);
        teamMode = new RadioButton("Project Team Coverage Gap");
        teamMode.setToggleGroup(modeGroup);
        modeGroup.selectedToggleProperty().addListener((obs, o, n) -> analyze());

        HBox controls = new HBox(14, new Label("Project:"), projectCombo, personalMode, teamMode);
        controls.setAlignment(Pos.CENTER_LEFT);

        scopeLabel = new Label("Select a project");
        scopeLabel.getStyleClass().add("section-title");
        summaryLabel = new Label();
        summaryLabel.getStyleClass().add("muted-text");
        summaryLabel.setWrapText(true);

        readinessBar = new ProgressBar(0.0);
        readinessBar.setPrefWidth(420);
        readinessBar.setPrefHeight(16);

        gapsTable = new TableView<>();
        gapsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        VBox.setVgrow(gapsTable, Priority.ALWAYS);

        TableColumn<SkillGapItem, String> prioCol = new TableColumn<>("Priority");
        prioCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().priorityLabel()));

        TableColumn<SkillGapItem, String> skCol = new TableColumn<>("Skill");
        skCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().skill().getName()));

        TableColumn<SkillGapItem, String> curCol = new TableColumn<>("Current Lv");
        curCol.setCellValueFactory(c -> new SimpleStringProperty("Lv " + c.getValue().currentLevel()));

        TableColumn<SkillGapItem, String> tgtCol = new TableColumn<>("Target Lv");
        tgtCol.setCellValueFactory(c -> new SimpleStringProperty("Lv " + c.getValue().targetLevel()));

        TableColumn<SkillGapItem, String> gainCol = new TableColumn<>("Score Impact");
        gainCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("+%.1f%%", c.getValue().potentialScoreGainPercent())));

        TableColumn<SkillGapItem, String> recCol = new TableColumn<>("Recommended Action");
        recCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().recommendation()));

        gapsTable.getColumns().addAll(prioCol, skCol, curCol, tgtCol, gainCol, recCol);

        VBox card = new VBox(12, scopeLabel, readinessBar, summaryLabel, gapsTable);
        card.getStyleClass().add("card");
        VBox.setVgrow(card, Priority.ALWAYS);

        root.getChildren().addAll(title, controls, card);
        refresh();
        return root;
    }

    private void analyze() {
        Project project = projectCombo.getValue();
        Student current = context.getEventBus().getCurrentStudent();
        if (project == null || current == null) {
            return;
        }
        try {
            Student freshStudent = context.getStudentService().reloadStudent(current.getId());
            SkillGapReport report = personalMode.isSelected()
                    ? context.getMatchingService().analyzeStudentSkillGap(freshStudent, project)
                    : context.getMatchingService().analyzeProjectTeamGap(project);

            scopeLabel.setText(report.scopeTitle() + String.format(" (%.1f%% Ready)", report.currentReadinessPercent()));
            readinessBar.setProgress(Math.max(0.0, Math.min(1.0, report.currentReadinessPercent() / 100.0)));
            summaryLabel.setText(report.summary());
            gapsTable.setItems(FXCollections.observableArrayList(report.gaps()));
        } catch (Exception ignored) {
        }
    }

    public void refresh() {
        if (projectCombo == null) return;
        try {
            Project previous = projectCombo.getValue();
            List<Project> projects = context.getProjectService().listAllProjects();
            projectCombo.setItems(FXCollections.observableArrayList(projects));
            if (!projects.isEmpty()) {
                Project toSelect = previous != null
                        ? projects.stream().filter(p -> p.getId() == previous.getId()).findFirst().orElse(projects.get(0))
                        : projects.get(0);
                projectCombo.setValue(toSelect);
                analyze();
            }
        } catch (Exception ignored) {
        }
    }
}
