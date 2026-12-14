package com.skillbridge.controller;

import com.skillbridge.database.DatabaseConfig;
import com.skillbridge.model.Student;
import com.skillbridge.desktop.AppContext;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Handles student sign-in, registration, and interactive MySQL connection/schema setup.
 */
public class AuthController {

    private final AppContext context;
    private final Runnable onLoginSuccess;
    private Label dbStatusBadge;

    public AuthController(AppContext context, Runnable onLoginSuccess) {
        this.context = context;
        this.onLoginSuccess = onLoginSuccess;
    }

    public Parent createView() {
        HBox root = new HBox();
        root.setPrefSize(1120, 700);

        VBox hero = buildHeroPane();
        HBox.setHgrow(hero, Priority.ALWAYS);

        VBox authPane = buildAuthFormPane();
        authPane.setPrefWidth(540);
        authPane.setMinWidth(480);

        root.getChildren().addAll(hero, authPane);
        refreshDbBadge();
        return root;
    }

    private VBox buildHeroPane() {
        VBox hero = new VBox(18);
        hero.getStyleClass().add("hero-panel");
        hero.setAlignment(Pos.CENTER_LEFT);

        Label badge = new Label("ACADEMIC TEAM FORMATION PLATFORM");
        badge.setStyle("-fx-background-color: rgba(59,130,246,0.28); -fx-text-fill: #93C5FD; -fx-padding: 5 12; -fx-background-radius: 999; -fx-font-weight: bold; -fx-font-size: 11px;");

        Label title = new Label("SkillBridge");
        title.setStyle("-fx-text-fill: white; -fx-font-size: 38px; -fx-font-weight: bold;");

        Label subtitle = new Label("Build balanced student project teams using weighted skill matching, transparent candidate explanations, and greedy set-cover team recommendations.");
        subtitle.setWrapText(true);
        subtitle.setStyle("-fx-text-fill: #CBD5E1; -fx-font-size: 15px; -fx-line-spacing: 3;");

        VBox highlights = new VBox(10);
        highlights.setPadding(new Insets(14, 0, 0, 0));
        highlights.getChildren().addAll(
                featureBullet("Weighted Skill Matching", "Scores proficiency & mandatory requirements with clear per-skill breakdowns."),
                featureBullet("Greedy Team Recommender", "Selects complementary teammates maximizing marginal skill coverage."),
                featureBullet("Skill Gap Analysis", "Identifies high-impact upskilling targets for students and project teams."),
                featureBullet("MySQL 8.x Persistence", "Real JDBC transactions for profiles, requirements, and team invitations.")
        );

        hero.getChildren().addAll(badge, title, subtitle, highlights);
        return hero;
    }

    private VBox featureBullet(String heading, String detail) {
        Label h = new Label("â€¢ " + heading);
        h.setStyle("-fx-text-fill: #F8FAFC; -fx-font-weight: bold; -fx-font-size: 13px;");
        Label d = new Label("  " + detail);
        d.setWrapText(true);
        d.setStyle("-fx-text-fill: #94A3B8; -fx-font-size: 12px;");
        return new VBox(2, h, d);
    }

    private VBox buildAuthFormPane() {
        VBox container = new VBox(16);
        container.setPadding(new Insets(28, 34, 28, 34));
        container.setAlignment(Pos.TOP_CENTER);
        container.setStyle("-fx-background-color: #FFFFFF;");

        dbStatusBadge = new Label("Checking MySQL...");
        Button configDbBtn = new Button("MySQL Setup / Test");
        configDbBtn.getStyleClass().add("secondary-button");
        configDbBtn.setOnAction(e -> showDbConfigDialog());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox dbBar = new HBox(10, dbStatusBadge, spacer, configDbBtn);
        dbBar.setAlignment(Pos.CENTER_LEFT);

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        tabs.getTabs().addAll(
                new Tab("Sign In", buildLoginForm()),
                new Tab("Register Student", buildRegisterForm())
        );

        container.getChildren().addAll(dbBar, tabs);
        return container;
    }

    private VBox buildLoginForm() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(20, 4, 10, 4));

        Label heading = new Label("Welcome back");
        heading.getStyleClass().add("page-title");

        TextField emailField = new TextField();
        emailField.setPromptText("student@skillbridge.edu");

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Enter password");

        Label errorLabel = new Label();
        errorLabel.setWrapText(true);
        errorLabel.setStyle("-fx-text-fill: #DC2626; -fx-font-weight: 600;");

        Button loginBtn = new Button("Sign In");
        loginBtn.getStyleClass().add("primary-button");
        loginBtn.setMaxWidth(Double.MAX_VALUE);

        loginBtn.setOnAction(e -> {
            errorLabel.setText("");
            try {
                Student student = context.getAuthService().login(emailField.getText(), passwordField.getText());
                context.getEventBus().setCurrentStudent(student);
                onLoginSuccess.run();
            } catch (Exception ex) {
                errorLabel.setText(ex.getMessage());
            }
        });

        VBox demoHint = new VBox(4);
        demoHint.setStyle("-fx-background-color: #F8FAFC; -fx-border-color: #E2E8F0; -fx-border-radius: 8; -fx-background-radius: 8; -fx-padding: 12;");
        Label hintTitle = new Label("Seeded Academic Accounts (after schema initialization):");
        hintTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
        Label hintBody = new Label("aarav@skillbridge.edu | priya@skillbridge.edu | rohan@skillbridge.edu\nSeeded demo password: SkillBridge@2026");
        hintBody.getStyleClass().add("muted-text");
        Button fillDemoBtn = new Button("Use Demo Student (Aarav)");
        fillDemoBtn.getStyleClass().add("secondary-button");
        fillDemoBtn.setOnAction(e -> {
            emailField.setText("aarav@skillbridge.edu");
            passwordField.setText("SkillBridge@2026");
        });
        demoHint.getChildren().addAll(hintTitle, hintBody, fillDemoBtn);

        box.getChildren().addAll(
                heading,
                new Label("Email"), emailField,
                new Label("Password"), passwordField,
                errorLabel,
                loginBtn,
                demoHint
        );
        return box;
    }

    private VBox buildRegisterForm() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(16, 4, 10, 4));

        TextField nameField = new TextField();
        nameField.setPromptText("Full Name");

        TextField emailField = new TextField();
        emailField.setPromptText("you@university.edu");

        PasswordField passField = new PasswordField();
        passField.setPromptText("Min 6 characters");

        TextField deptField = new TextField("Computer Science");

        Spinner<Integer> yearSpinner = new Spinner<>(1, 6, 3);
        yearSpinner.setEditable(true);
        Spinner<Integer> hoursSpinner = new Spinner<>(1, 60, 12);
        hoursSpinner.setEditable(true);

        TextField roleField = new TextField("Full-Stack Developer");
        TextArea bioArea = new TextArea();
        bioArea.setPromptText("Short bio, interests, and project goals...");
        bioArea.setPrefRowCount(2);

        Label feedback = new Label();
        feedback.setWrapText(true);
        feedback.setStyle("-fx-text-fill: #DC2626; -fx-font-weight: 600;");

        Button registerBtn = new Button("Create Student Account");
        registerBtn.getStyleClass().add("success-button");
        registerBtn.setMaxWidth(Double.MAX_VALUE);

        registerBtn.setOnAction(e -> {
            feedback.setText("");
            try {
                Student created = context.getAuthService().register(
                        nameField.getText(),
                        emailField.getText(),
                        passField.getText(),
                        deptField.getText(),
                        yearSpinner.getValue(),
                        hoursSpinner.getValue(),
                        roleField.getText(),
                        bioArea.getText()
                );
                context.getEventBus().setCurrentStudent(created);
                onLoginSuccess.run();
            } catch (Exception ex) {
                feedback.setText(ex.getMessage());
            }
        });

        HBox academicRow = new HBox(10,
                new VBox(4, new Label("Academic Year"), yearSpinner),
                new VBox(4, new Label("Avail. hrs/wk"), hoursSpinner));

        box.getChildren().addAll(
                new Label("Full Name"), nameField,
                new Label("Email"), emailField,
                new Label("Password"), passField,
                new Label("Department"), deptField,
                academicRow,
                new Label("Preferred Role"), roleField,
                new Label("Bio"), bioArea,
                feedback,
                registerBtn
        );
        return box;
    }

    private void refreshDbBadge() {
        String status = context.getConnectionManager().testConnectivity();
        boolean ok = status.startsWith("Connected:");
        dbStatusBadge.setText(ok ? "MySQL Connected" : "MySQL Not Connected");
        dbStatusBadge.getStyleClass().setAll(ok ? "status-pill-ok" : "status-pill-err");
    }

    private void showDbConfigDialog() {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("MySQL 8.x Connection & Schema Setup");
        dialog.setHeaderText("Configure JDBC connection and initialize the SkillBridge schema & demo seed data.");

        DatabaseConfig current = context.getConnectionManager().getConfig();
        TextField urlField = new TextField(current.getUrl());
        urlField.setPrefWidth(420);
        TextField userField = new TextField(current.getUser().isBlank() ? "root" : current.getUser());
        PasswordField passField = new PasswordField();
        passField.setText(current.getPassword());
        javafx.scene.control.CheckBox savePropsCheck = new javafx.scene.control.CheckBox(
                "Save locally to config/db.properties (gitignored)");
        savePropsCheck.setSelected(true);

        Label resultLabel = new Label(context.getConnectionManager().testConnectivity());
        resultLabel.setWrapText(true);

        Button testBtn = new Button("Test Connection");
        Button initBtn = new Button("Test & Initialize Schema + Seed");
        initBtn.getStyleClass().add("primary-button");

        testBtn.setOnAction(e -> {
            DatabaseConfig updated = new DatabaseConfig(urlField.getText().trim(), userField.getText().trim(), passField.getText());
            context.getConnectionManager().reloadConfig(updated);
            resultLabel.setText(context.getConnectionManager().testConnectivity());
            refreshDbBadge();
        });

        initBtn.setOnAction(e -> {
            DatabaseConfig updated = new DatabaseConfig(urlField.getText().trim(), userField.getText().trim(), passField.getText());
            context.getConnectionManager().reloadConfig(updated);
            try {
                context.getSchemaInitializer().initializeSchemaAndSeed();
                if (savePropsCheck.isSelected()) {
                    savePropertiesLocally(updated);
                    resultLabel.setText("Success! Schema verified/created, seed data ready, and config/db.properties saved.");
                } else {
                    resultLabel.setText("Success! Schema verified/created and seed data ready (session-only credentials).");
                }
                refreshDbBadge();
            } catch (Exception ex) {
                resultLabel.setText("Error: " + ex.getMessage());
            }
        });

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.addRow(0, new Label("JDBC URL:"), urlField);
        grid.addRow(1, new Label("Username:"), userField);
        grid.addRow(2, new Label("Password:"), passField);
        grid.add(savePropsCheck, 1, 3);
        grid.add(new HBox(10, testBtn, initBtn), 1, 4);
        grid.add(resultLabel, 1, 5);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    private void savePropertiesLocally(DatabaseConfig cfg) {
        try {
            Path dir = Files.exists(Paths.get("config")) || !Files.exists(Paths.get("..", "config"))
                    ? Paths.get("config")
                    : Paths.get("..", "config");
            Files.createDirectories(dir);
            String content = "db.url=" + cfg.getUrl() + System.lineSeparator()
                    + "db.user=" + cfg.getUser() + System.lineSeparator()
                    + "db.password=" + cfg.getPassword() + System.lineSeparator();
            Files.writeString(dir.resolve("db.properties"), content);
        } catch (Exception ex) {
            new Alert(Alert.AlertType.WARNING, "Connected, but could not write config/db.properties: " + ex.getMessage()).show();
        }
    }
}
