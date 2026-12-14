package com.skillbridge.controller;

import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.desktop.AppContext;
import com.skillbridge.desktop.AppEventBus;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Project creation, discovery filtering, team roster view, and weighted skill requirement editor.
 */
public class ProjectsController {

    private final AppContext context;

    private TextField searchField;
    private ComboBox<String> statusFilter;
    private CheckBox onlyMineCheck;
    private TableView<Project> projectsTable;

    private Label detailTitle;
    private Label detailMeta;
    private TextArea detailDesc;
    private ListView<String> membersList;
    private TableView<ProjectSkillRequirement> reqsTable;
    private HBox reqEditorBar;
    private ComboBox<String> reqSkillCombo;
    private Spinner<Integer> reqLevelSpinner;
    private Spinner<Double> reqWeightSpinner;
    private CheckBox reqMandatoryCheck;

    private List<Project> cachedProjects = List.of();
    private Project selectedProject;

    public ProjectsController(AppContext context) {
        this.context = context;
        this.context.getEventBus().subscribe(event -> {
            if (event == AppEventBus.EventType.SESSION_CHANGED
                    || event == AppEventBus.EventType.PROJECTS_UPDATED
                    || event == AppEventBus.EventType.PROFILE_UPDATED) {
                refresh();
            }
        });
    }

    public Parent createView() {
        VBox root = new VBox(14);
        root.setPadding(new Insets(24));

        // Top filter & creation toolbar
        Label title = new Label("Projects & Skill Requirements");
        title.getStyleClass().add("page-title");

        searchField = new TextField();
        searchField.setPromptText("Search title, category, or skill...");
        searchField.setPrefWidth(240);
        searchField.textProperty().addListener((obs, o, n) -> applyFilters());

        statusFilter = new ComboBox<>(FXCollections.observableArrayList("ALL", "OPEN", "IN_PROGRESS", "COMPLETED"));
        statusFilter.setValue("ALL");
        statusFilter.valueProperty().addListener((obs, o, n) -> applyFilters());

        onlyMineCheck = new CheckBox("Only My Projects");
        onlyMineCheck.selectedProperty().addListener((obs, o, n) -> applyFilters());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button newProjBtn = new Button("+ Create Project");
        newProjBtn.getStyleClass().add("primary-button");
        newProjBtn.setOnAction(e -> showCreateProjectDialog());

        HBox toolbar = new HBox(10, searchField, statusFilter, onlyMineCheck, spacer, newProjBtn);
        toolbar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        // Master-detail split
        projectsTable = buildProjectsTable();
        projectsTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> showProjectDetails(newVal));

        VBox leftCard = new VBox(10, new Label("Project Directory"), projectsTable);
        leftCard.getStyleClass().add("card");
        VBox.setVgrow(projectsTable, Priority.ALWAYS);
        HBox.setHgrow(leftCard, Priority.ALWAYS);

        VBox rightCard = buildDetailPane();
        rightCard.setPrefWidth(490);
        rightCard.setMinWidth(450);

        HBox body = new HBox(16, leftCard, rightCard);
        VBox.setVgrow(body, Priority.ALWAYS);

        root.getChildren().addAll(title, toolbar, body);
        refresh();
        return root;
    }

    private TableView<Project> buildProjectsTable() {
        TableView<Project> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<Project, String> titleCol = new TableColumn<>("Project Title");
        titleCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getTitle()));

        TableColumn<Project, String> catCol = new TableColumn<>("Category");
        catCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCategory()));

        TableColumn<Project, String> ownerCol = new TableColumn<>("Owner");
        ownerCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getOwnerName()));

        TableColumn<Project, String> teamCol = new TableColumn<>("Team");
        teamCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getMembers().size() + "/" + c.getValue().getMaxTeamSize()));

        TableColumn<Project, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus().name()));

        TableColumn<Project, String> fitCol = new TableColumn<>("Your Match");
        fitCol.setCellValueFactory(c -> {
            Student current = context.getEventBus().getCurrentStudent();
            if (current == null) return new SimpleStringProperty("-");
            MatchResult res = context.getMatchingService().evaluateStudentForProject(current, c.getValue());
            return new SimpleStringProperty(String.format("%.1f%%", res.getWeightedScorePercent()));
        });

        table.getColumns().addAll(titleCol, catCol, ownerCol, teamCol, statusCol, fitCol);
        return table;
    }

    private VBox buildDetailPane() {
        VBox card = new VBox(10);
        card.getStyleClass().add("card");

        detailTitle = new Label("Select a project");
        detailTitle.getStyleClass().add("section-title");
        detailMeta = new Label("Click any project row to inspect details, team roster, and skill requirements.");
        detailMeta.getStyleClass().add("muted-text");
        detailMeta.setWrapText(true);

        detailDesc = new TextArea();
        detailDesc.setEditable(false);
        detailDesc.setWrapText(true);
        detailDesc.setPrefRowCount(3);

        membersList = new ListView<>();
        membersList.setPrefHeight(90);

        reqsTable = new TableView<>();
        reqsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        VBox.setVgrow(reqsTable, Priority.ALWAYS);

        TableColumn<ProjectSkillRequirement, String> skCol = new TableColumn<>("Skill");
        skCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSkill().getName()));

        TableColumn<ProjectSkillRequirement, String> minCol = new TableColumn<>("Min Lv");
        minCol.setCellValueFactory(c -> new SimpleStringProperty("Lv " + c.getValue().getMinProficiency()));

        TableColumn<ProjectSkillRequirement, String> wtCol = new TableColumn<>("Weight");
        wtCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.1f", c.getValue().getWeight())));

        TableColumn<ProjectSkillRequirement, String> mandCol = new TableColumn<>("Mandatory");
        mandCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().isMandatory() ? "Yes" : "No"));

        TableColumn<ProjectSkillRequirement, ProjectSkillRequirement> delCol = new TableColumn<>("Action");
        delCol.setCellValueFactory(param -> new ReadOnlyObjectWrapper<>(param.getValue()));
        delCol.setCellFactory(col -> new TableCell<>() {
            private final Button rmBtn = new Button("Delete");

            {
                rmBtn.getStyleClass().add("danger-button");
            }

            @Override
            protected void updateItem(ProjectSkillRequirement item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    rmBtn.setOnAction(null);
                    setGraphic(null);
                    return;
                }
                Student current = context.getEventBus().getCurrentStudent();
                boolean isOwner = selectedProject != null && current != null
                        && selectedProject.getOwnerId() == current.getId();
                if (!isOwner) {
                    rmBtn.setOnAction(null);
                    setGraphic(null);
                    return;
                }
                rmBtn.setOnAction(e -> removeRequirement(item));
                setGraphic(rmBtn);
            }
        });

        reqsTable.getColumns().addAll(skCol, minCol, wtCol, mandCol, delCol);

        reqSkillCombo = new ComboBox<>();
        reqSkillCombo.setEditable(true);
        reqSkillCombo.setPromptText("Skill");
        reqSkillCombo.setPrefWidth(130);

        reqLevelSpinner = new Spinner<>(1, 5, 3);
        reqLevelSpinner.setPrefWidth(65);
        reqWeightSpinner = new Spinner<>(0.5, 10.0, 2.0, 0.5);
        reqWeightSpinner.setPrefWidth(70);
        reqMandatoryCheck = new CheckBox("Mandatory");

        Button addReqBtn = new Button("Save Req");
        addReqBtn.getStyleClass().add("success-button");
        addReqBtn.setOnAction(e -> saveRequirement());

        reqEditorBar = new HBox(6, reqSkillCombo, reqLevelSpinner, reqWeightSpinner, reqMandatoryCheck, addReqBtn);
        reqEditorBar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        reqEditorBar.setVisible(false);
        reqEditorBar.setManaged(false);

        card.getChildren().addAll(
                detailTitle,
                detailMeta,
                detailDesc,
                new Label("Current Team Roster"),
                membersList,
                new Label("Weighted Skill Requirements"),
                reqEditorBar,
                reqsTable
        );
        return card;
    }

    private void showProjectDetails(Project project) {
        this.selectedProject = project;
        if (project == null) {
            detailTitle.setText("Select a project");
            detailMeta.setText("");
            detailDesc.clear();
            membersList.getItems().clear();
            reqsTable.getItems().clear();
            reqEditorBar.setVisible(false);
            reqEditorBar.setManaged(false);
            reqsTable.refresh();
            return;
        }
        detailTitle.setText(project.getTitle());
        detailMeta.setText(String.format("Lead: %s | Category: %s | Duration: %d wks | Open Slots: %d",
                project.getOwnerName(), project.getCategory(), project.getDeadlineWeeks(), project.getOpenSlots()));
        detailDesc.setText(project.getDescription());

        List<String> memberLines = project.getMembers().stream()
                .map(m -> m.getStudent().getFullName() + " â€” " + m.getProjectRole()
                        + " (" + m.getStudent().getDepartment() + ")")
                .toList();
        membersList.setItems(FXCollections.observableArrayList(memberLines));

        Student current = context.getEventBus().getCurrentStudent();
        boolean isOwner = current != null && project.getOwnerId() == current.getId();
        reqEditorBar.setVisible(isOwner);
        reqEditorBar.setManaged(isOwner);

        reqsTable.setItems(FXCollections.observableArrayList(project.getRequirements()));
        reqsTable.refresh();
    }

    private void saveRequirement() {
        Student current = context.getEventBus().getCurrentStudent();
        if (selectedProject == null || current == null) return;
        String skillName = reqSkillCombo.getEditor().getText();
        if (skillName == null || skillName.isBlank()) {
            skillName = reqSkillCombo.getValue();
        }
        try {
            Project updated = context.getProjectService().addOrUpdateRequirement(
                    selectedProject,
                    current.getId(),
                    skillName,
                    "General",
                    reqLevelSpinner.getValue(),
                    reqWeightSpinner.getValue(),
                    reqMandatoryCheck.isSelected()
            );
            context.getEventBus().publish(AppEventBus.EventType.PROJECTS_UPDATED);
            showProjectDetails(updated);
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
        }
    }

    private void removeRequirement(ProjectSkillRequirement req) {
        Student current = context.getEventBus().getCurrentStudent();
        if (selectedProject == null || current == null || req == null) return;
        try {
            Project updated = context.getProjectService().removeRequirement(
                    selectedProject, current.getId(), req.getSkill().getId());
            context.getEventBus().publish(AppEventBus.EventType.PROJECTS_UPDATED);
            showProjectDetails(updated);
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
        }
    }

    private void showCreateProjectDialog() {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null) return;

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Create New Project");
        dialog.setHeaderText("Define a new project and start recruiting teammates.");

        TextField titleField = new TextField();
        TextField catField = new TextField("Software Engineering");
        Spinner<Integer> sizeSpinner = new Spinner<>(2, 12, 4);
        Spinner<Integer> weeksSpinner = new Spinner<>(1, 52, 8);
        TextArea descArea = new TextArea();
        descArea.setPrefRowCount(4);
        descArea.setWrapText(true);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.addRow(0, new Label("Project Title:"), titleField);
        grid.addRow(1, new Label("Category:"), catField);
        grid.addRow(2, new Label("Max Team Size:"), sizeSpinner);
        grid.addRow(3, new Label("Duration (weeks):"), weeksSpinner);
        grid.addRow(4, new Label("Description:"), descArea);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dialog.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.OK) {
                try {
                    Project created = context.getProjectService().createProject(
                            current.getId(),
                            titleField.getText(),
                            descArea.getText(),
                            catField.getText(),
                            sizeSpinner.getValue(),
                            weeksSpinner.getValue()
                    );
                    context.getEventBus().publish(AppEventBus.EventType.PROJECTS_UPDATED);
                    projectsTable.getSelectionModel().select(created);
                } catch (Exception ex) {
                    new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
                }
            }
        });
    }

    private void applyFilters() {
        Student current = context.getEventBus().getCurrentStudent();
        String kw = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        String st = statusFilter.getValue();
        boolean onlyMine = onlyMineCheck.isSelected();

        List<Project> filtered = cachedProjects.stream()
                .filter(p -> "ALL".equals(st) || p.getStatus().name().equals(st))
                .filter(p -> !onlyMine || (current != null && p.hasMember(current.getId())))
                .filter(p -> kw.isEmpty()
                        || p.getTitle().toLowerCase().contains(kw)
                        || p.getCategory().toLowerCase().contains(kw)
                        || p.getDescription().toLowerCase().contains(kw)
                        || p.getRequirements().stream().anyMatch(r -> r.getSkill().getName().toLowerCase().contains(kw)))
                .toList();

        projectsTable.setItems(FXCollections.observableArrayList(filtered));
        if (!filtered.isEmpty()) {
            long targetId = selectedProject != null ? selectedProject.getId() : filtered.get(0).getId();
            Project toSelect = filtered.stream().filter(p -> p.getId() == targetId).findFirst().orElse(filtered.get(0));
            projectsTable.getSelectionModel().select(toSelect);
            showProjectDetails(toSelect);
        } else {
            showProjectDetails(null);
        }
    }

    public void refresh() {
        if (projectsTable == null) return;
        try {
            cachedProjects = context.getProjectService().listAllProjects();
            List<String> skillNames = context.getStudentService().listAllSkills().stream()
                    .map(Skill::getName)
                    .toList();
            reqSkillCombo.setItems(FXCollections.observableArrayList(skillNames));
            applyFilters();
        } catch (Exception ignored) {
        }
    }
}
