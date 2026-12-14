package com.skillbridge.controller;

import com.skillbridge.model.Student;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.desktop.AppContext;
import com.skillbridge.desktop.AppEventBus;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Primary authenticated application shell with sidebar navigation and reactive view switching.
 */
public class MainShellController {

    private final AppContext context;
    private final Runnable onSignOut;

    private final StackPane contentArea = new StackPane();
    private final Map<String, Parent> views = new LinkedHashMap<>();
    private final Map<String, Button> navButtons = new LinkedHashMap<>();

    private Label userBadgeName;
    private Label userBadgeMeta;
    private Button invitationsBtn;

    public MainShellController(AppContext context, Runnable onSignOut) {
        this.context = context;
        this.onSignOut = onSignOut;
        this.context.getEventBus().subscribe(event -> {
            if (event == AppEventBus.EventType.SESSION_CHANGED
                    || event == AppEventBus.EventType.PROFILE_UPDATED
                    || event == AppEventBus.EventType.INVITATIONS_UPDATED) {
                updateSidebarBadges();
            }
        });
    }

    public Parent createView() {
        BorderPane root = new BorderPane();
        root.setPrefSize(1240, 760);

        DashboardController dashboard = new DashboardController(context, this::navigateTo);
        ProfileController profile = new ProfileController(context);
        ProjectsController projects = new ProjectsController(context);
        MatchingController matching = new MatchingController(context);
        InvitationsController invitations = new InvitationsController(context);
        SkillGapController gaps = new SkillGapController(context);

        views.put("DASHBOARD", dashboard.createView());
        views.put("PROFILE", profile.createView());
        views.put("PROJECTS", projects.createView());
        views.put("MATCHING", matching.createView());
        views.put("INVITATIONS", invitations.createView());
        views.put("GAPS", gaps.createView());

        root.setLeft(buildSidebar());
        root.setCenter(contentArea);

        navigateTo("DASHBOARD");
        updateSidebarBadges();
        return root;
    }

    private VBox buildSidebar() {
        VBox sidebar = new VBox(6);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(245);

        Label brand = new Label("SkillBridge");
        brand.getStyleClass().add("brand-title");
        Label sub = new Label("Smart Team Formation");
        sub.getStyleClass().add("brand-subtitle");

        userBadgeName = new Label("Student");
        userBadgeName.setStyle("-fx-text-fill: #F8FAFC; -fx-font-weight: bold; -fx-font-size: 13px;");
        userBadgeMeta = new Label("");
        userBadgeMeta.setStyle("-fx-text-fill: #94A3B8; -fx-font-size: 11px;");
        userBadgeMeta.setWrapText(true);

        VBox userCard = new VBox(2, userBadgeName, userBadgeMeta);
        userCard.setStyle("-fx-background-color: #1E293B; -fx-padding: 10 12; -fx-background-radius: 8;");
        VBox.setMargin(userCard, new Insets(8, 0, 12, 0));

        Button dashBtn = navButton("Dashboard", "DASHBOARD");
        Button profBtn = navButton("My Profile & Skills", "PROFILE");
        Button projBtn = navButton("Projects & Requirements", "PROJECTS");
        Button matchBtn = navButton("Matching & Greedy Team", "MATCHING");
        invitationsBtn = navButton("Team Invitations", "INVITATIONS");
        Button gapsBtn = navButton("Skill Gap Analysis", "GAPS");

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        Button signOutBtn = new Button("Sign Out");
        signOutBtn.getStyleClass().add("secondary-button");
        signOutBtn.setMaxWidth(Double.MAX_VALUE);
        signOutBtn.setOnAction(e -> {
            context.getEventBus().setCurrentStudent(null);
            onSignOut.run();
        });

        sidebar.getChildren().addAll(
                brand, sub, userCard,
                dashBtn, profBtn, projBtn, matchBtn, invitationsBtn, gapsBtn,
                spacer, signOutBtn
        );
        return sidebar;
    }

    private Button navButton(String text, String route) {
        Button btn = new Button(text);
        btn.getStyleClass().add("nav-button");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setOnAction(e -> navigateTo(route));
        navButtons.put(route, btn);
        return btn;
    }

    public void navigateTo(String route) {
        Parent view = views.get(route);
        if (view != null) {
            contentArea.getChildren().setAll(view);
        }
        navButtons.forEach((key, btn) -> {
            btn.getStyleClass().remove("nav-button-active");
            if (key.equals(route)) {
                btn.getStyleClass().add("nav-button-active");
            }
        });
    }

    private void updateSidebarBadges() {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null || userBadgeName == null) return;
        userBadgeName.setText(current.getFullName());
        userBadgeMeta.setText(current.getDepartment() + " â€¢ Year " + current.getAcademicYear());
        try {
            long pendingCount = context.getInvitationService().getIncomingInvitations(current.getId()).stream()
                    .filter(i -> i.getStatus() == TeamInvitation.InvitationStatus.PENDING)
                    .count();
            invitationsBtn.setText(pendingCount > 0
                    ? "Team Invitations (" + pendingCount + ")"
                    : "Team Invitations");
        } catch (Exception ignored) {
        }
    }
}
