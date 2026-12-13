package com.skillbridge.controller;

import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.service.AppContext;
import com.skillbridge.service.AppEventBus;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Manages student profile metadata and their proficiency-rated skill portfolio.
 */
public class ProfileController {

    private final AppContext context;

    private TextField nameField;
    private TextField deptField;
    private Spinner<Integer> yearSpinner;
    private Spinner<Integer> hoursSpinner;
    private TextField roleField;
    private TextArea bioArea;
    private Label profileStatus;

    private ComboBox<String> skillCombo;
    private ComboBox<String> categoryCombo;
    private Spinner<Integer> levelSpinner;
    private Spinner<Double> yearsSpinner;
    private TableView<StudentSkill> skillsTable;

    public ProfileController(AppContext context) {
        this.context = context;
        this.context.getEventBus().subscribe(event -> {
            if (event == AppEventBus.EventType.SESSION_CHANGED || event == AppEventBus.EventType.PROFILE_UPDATED) {
                refresh();
            }
        });
    }

    public Parent createView() {
        HBox root = new HBox(18);
        root.setPadding(new Insets(24));

        VBox profileCard = buildProfileCard();
        profileCard.setPrefWidth(390);

        VBox skillsCard = buildSkillsCard();
        HBox.setHgrow(skillsCard, Priority.ALWAYS);

        root.getChildren().addAll(profileCard, skillsCard);
        refresh();
        return root;
    }

    private VBox buildProfileCard() {
        VBox card = new VBox(10);
        card.getStyleClass().add("card");

        Label title = new Label("My Student Profile");
        title.getStyleClass().add("section-title");

        nameField = new TextField();
        deptField = new TextField();
        yearSpinner = new Spinner<>(1, 6, 3);
        yearSpinner.setEditable(true);
        hoursSpinner = new Spinner<>(1, 60, 12);
        hoursSpinner.setEditable(true);
        roleField = new TextField();
        bioArea = new TextArea();
        bioArea.setPrefRowCount(4);
        bioArea.setWrapText(true);
        profileStatus = new Label();
        profileStatus.getStyleClass().add("muted-text");

        Button saveBtn = new Button("Save Profile Changes");
        saveBtn.getStyleClass().add("primary-button");
        saveBtn.setMaxWidth(Double.MAX_VALUE);
        saveBtn.setOnAction(e -> saveProfile());

        card.getChildren().addAll(
                title,
                new Label("Full Name"), nameField,
                new Label("Department"), deptField,
                new HBox(10,
                        new VBox(4, new Label("Year"), yearSpinner),
                        new VBox(4, new Label("Avail. hrs/wk"), hoursSpinner)),
                new Label("Preferred Role"), roleField,
                new Label("Bio & Project Interests"), bioArea,
                saveBtn,
                profileStatus
        );
        return card;
    }

    private VBox buildSkillsCard() {
        VBox card = new VBox(12);
        card.getStyleClass().add("card");

        Label title = new Label("My Skill Portfolio");
        title.getStyleClass().add("section-title");
        Label subtitle = new Label("Select a catalog skill or type a custom skill, set proficiency (1-5), and save.");
        subtitle.getStyleClass().add("muted-text");

        skillCombo = new ComboBox<>();
        skillCombo.setEditable(true);
        skillCombo.setPromptText("Select or type skill (e.g., Java)");
        skillCombo.setPrefWidth(190);

        categoryCombo = new ComboBox<>(FXCollections.observableArrayList(
                "Backend", "Frontend", "Database", "AI / Data", "DevOps", "Design", "CS Core", "Quality", "General"));
        categoryCombo.setValue("Backend");
        categoryCombo.setPrefWidth(120);

        levelSpinner = new Spinner<>(1, 5, 3);
        levelSpinner.setPrefWidth(75);
        yearsSpinner = new Spinner<>(0.0, 15.0, 1.0, 0.5);
        yearsSpinner.setEditable(true);
        yearsSpinner.setPrefWidth(80);

        Button addSkillBtn = new Button("Add / Update Skill");
        addSkillBtn.getStyleClass().add("success-button");
        addSkillBtn.setOnAction(e -> saveSkill());

        HBox addBar = new HBox(8,
                new VBox(3, new Label("Skill"), skillCombo),
                new VBox(3, new Label("Category"), categoryCombo),
                new VBox(3, new Label("Level (1-5)"), levelSpinner),
                new VBox(3, new Label("Years"), yearsSpinner),
                new VBox(18, new Label(""), addSkillBtn));

        skillsTable = new TableView<>();
        skillsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        VBox.setVgrow(skillsTable, Priority.ALWAYS);

        TableColumn<StudentSkill, String> nameCol = new TableColumn<>("Skill");
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSkill().getName()));

        TableColumn<StudentSkill, String> catCol = new TableColumn<>("Category");
        catCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSkill().getCategory()));

        TableColumn<StudentSkill, String> lvlCol = new TableColumn<>("Proficiency");
        lvlCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProficiencyLabel()));

        TableColumn<StudentSkill, String> yrsCol = new TableColumn<>("Experience");
        yrsCol.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.1f yrs", c.getValue().getYearsExperience())));

        TableColumn<StudentSkill, Void> removeCol = new TableColumn<>("Action");
        removeCol.setCellFactory(col -> new TableCell<>() {
            private final Button removeBtn = new Button("Remove");

            {
                removeBtn.getStyleClass().add("danger-button");
                removeBtn.setOnAction(e -> removeSkill(getTableView().getItems().get(getIndex())));
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : removeBtn);
            }
        });

        skillsTable.getColumns().addAll(nameCol, catCol, lvlCol, yrsCol, removeCol);
        card.getChildren().addAll(title, subtitle, addBar, skillsTable);
        return card;
    }

    private void saveProfile() {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null) return;
        try {
            Student updated = context.getStudentService().updateProfile(
                    current,
                    nameField.getText(),
                    deptField.getText(),
                    yearSpinner.getValue(),
                    hoursSpinner.getValue(),
                    roleField.getText(),
                    bioArea.getText()
            );
            context.getEventBus().setCurrentStudent(updated);
            context.getEventBus().publish(AppEventBus.EventType.PROFILE_UPDATED);
            profileStatus.setText("Profile saved to MySQL.");
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
        }
    }

    private void saveSkill() {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null) return;
        String skillName = skillCombo.getEditor().getText();
        if (skillName == null || skillName.isBlank()) {
            skillName = skillCombo.getValue();
        }
        try {
            Student updated = context.getStudentService().addOrUpdateSkill(
                    current.getId(),
                    skillName,
                    categoryCombo.getValue(),
                    levelSpinner.getValue(),
                    yearsSpinner.getValue()
            );
            context.getEventBus().setCurrentStudent(updated);
            context.getEventBus().publish(AppEventBus.EventType.PROFILE_UPDATED);
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
        }
    }

    private void removeSkill(StudentSkill skill) {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null || skill == null) return;
        try {
            Student updated = context.getStudentService().removeSkill(current.getId(), skill.getSkill().getId());
            context.getEventBus().setCurrentStudent(updated);
            context.getEventBus().publish(AppEventBus.EventType.PROFILE_UPDATED);
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
        }
    }

    public void refresh() {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null || skillsTable == null) return;
        try {
            Student fresh = context.getStudentService().reloadStudent(current.getId());
            nameField.setText(fresh.getFullName());
            deptField.setText(fresh.getDepartment());
            yearSpinner.getValueFactory().setValue(fresh.getAcademicYear());
            hoursSpinner.getValueFactory().setValue(fresh.getAvailabilityHours());
            roleField.setText(fresh.getPreferredRole());
            bioArea.setText(fresh.getBio());

            skillsTable.setItems(FXCollections.observableArrayList(fresh.getSkills()));

            List<String> catalogNames = context.getStudentService().listAllSkills().stream()
                    .map(Skill::getName)
                    .toList();
            skillCombo.setItems(FXCollections.observableArrayList(catalogNames));
        } catch (Exception ignored) {
        }
    }
}
