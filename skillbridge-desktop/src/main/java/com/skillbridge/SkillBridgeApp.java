package com.skillbridge;

import com.skillbridge.controller.AuthController;
import com.skillbridge.controller.MainShellController;
import com.skillbridge.desktop.AppContext;
import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.util.Objects;

/**
 * JavaFX entry point for the SkillBridge desktop application.
 */
public class SkillBridgeApp extends Application {

    private Stage primaryStage;
    private AppContext context;

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        this.context = new AppContext();

        primaryStage.setTitle("SkillBridge â€” Academic Skill Matching & Team Formation");
        primaryStage.setMinWidth(1040);
        primaryStage.setMinHeight(680);

        showAuthScreen();
        primaryStage.show();
    }

    private void showAuthScreen() {
        AuthController auth = new AuthController(context, this::showMainShell);
        setSceneRoot(auth.createView(), 1120, 700);
    }

    private void showMainShell() {
        MainShellController shell = new MainShellController(context, this::showAuthScreen);
        setSceneRoot(shell.createView(), 1260, 780);
    }

    private void setSceneRoot(Parent root, double width, double height) {
        Scene scene = new Scene(root, width, height);
        String css = Objects.requireNonNull(getClass().getResource("/styles/skillbridge.css")).toExternalForm();
        scene.getStylesheets().add(css);
        primaryStage.setScene(scene);
        primaryStage.centerOnScreen();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
