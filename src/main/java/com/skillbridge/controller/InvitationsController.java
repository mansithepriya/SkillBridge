package com.skillbridge.controller;

import com.skillbridge.model.Student;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.service.AppContext;
import com.skillbridge.service.AppEventBus;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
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
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Card-based Team Invitations workspace for managing incoming responses and outgoing invitations,
 * synchronized with MySQL via InvitationService.
 */
public class InvitationsController {

    private static final int MESSAGE_PREVIEW_LIMIT = 140;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy 'at' h:mm a");

    private final AppContext context;
    private final Map<Long, String> processingActionByInvitationId = new HashMap<>();

    private TabSection incomingSection;
    private TabSection sentSection;

    private HBox toastBanner;
    private Label toastLabel;
    private PauseTransition toastTimer;

    public InvitationsController(AppContext context) {
        this.context = context;
        this.context.getEventBus().subscribe(event -> {
            if (event == AppEventBus.EventType.SESSION_CHANGED
                    || event == AppEventBus.EventType.INVITATIONS_UPDATED
                    || event == AppEventBus.EventType.PROJECTS_UPDATED) {
                refresh();
            }
        });
    }

    public Parent createView() {
        VBox content = new VBox(16);
        content.setPadding(new Insets(24));

        Label title = new Label("Team Invitations");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Review incoming project invitations and track responses to the teammates you have invited.");
        subtitle.getStyleClass().add("muted-text");

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        incomingSection = createTabSection(true);
        sentSection = createTabSection(false);

        tabs.getTabs().addAll(
                new Tab("Incoming Invitations", incomingSection.root),
                new Tab("Sent Invitations", sentSection.root)
        );

        content.getChildren().addAll(new VBox(2, title, subtitle), tabs);

        toastBanner = buildToastBanner();
        StackPane rootStack = new StackPane(content, toastBanner);
        StackPane.setAlignment(toastBanner, Pos.TOP_RIGHT);
        StackPane.setMargin(toastBanner, new Insets(18, 24, 0, 0));

        refresh();
        return rootStack;
    }

    private TabSection createTabSection(boolean incoming) {
        TabSection section = new TabSection(incoming);

        section.totalValue = new Label("0");
        section.pendingValue = new Label("0");
        section.acceptedValue = new Label("0");
        section.declinedValue = new Label("0");

        HBox summaryRow = new HBox(12,
                summaryChip("Total", section.totalValue, null),
                summaryChip("Pending", section.pendingValue, "#D97706"),
                summaryChip("Accepted", section.acceptedValue, "#059669"),
                summaryChip("Declined", section.declinedValue, "#DC2626")
        );

        section.searchField = new TextField();
        section.searchField.setPromptText(incoming
                ? "Search project, sender, role, or message..."
                : "Search project, recipient, role, or message...");
        HBox.setHgrow(section.searchField, Priority.ALWAYS);
        section.searchField.textProperty().addListener((obs, o, n) -> renderSectionCards(section));

        section.statusFilter = new ComboBox<>(incoming
                ? FXCollections.observableArrayList("All", "Pending", "Accepted", "Declined")
                : FXCollections.observableArrayList("All", "Pending", "Accepted", "Declined", "Cancelled"));
        section.statusFilter.setValue("All");
        section.statusFilter.setPrefWidth(145);
        section.statusFilter.valueProperty().addListener((obs, o, n) -> renderSectionCards(section));

        HBox filterBar = new HBox(10, section.searchField, section.statusFilter);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        section.cardsContainer = new VBox(14);
        section.cardsContainer.setPadding(new Insets(4, 4, 16, 4));
        section.cardsContainer.setFillWidth(true);

        ScrollPane scrollPane = new ScrollPane(section.cardsContainer);
        scrollPane.getStyleClass().add("invitations-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        VBox container = new VBox(14, summaryRow, filterBar, scrollPane);
        container.setPadding(new Insets(16, 2, 0, 2));
        VBox.setVgrow(container, Priority.ALWAYS);
        section.root = container;
        return section;
    }

    private VBox summaryChip(String labelText, Label valueLabel, String accentColor) {
        valueLabel.getStyleClass().add("summary-chip-value");
        if (accentColor != null) {
            valueLabel.setStyle("-fx-text-fill: " + accentColor + ";");
        }
        Label label = new Label(labelText);
        label.getStyleClass().add("summary-chip-label");

        VBox chip = new VBox(2, label, valueLabel);
        chip.getStyleClass().add("summary-chip");
        HBox.setHgrow(chip, Priority.ALWAYS);
        return chip;
    }

    private void renderSectionCards(TabSection section) {
        List<TeamInvitation> items = section.allItems;

        long pendingCount = items.stream().filter(i -> i.getStatus() == TeamInvitation.InvitationStatus.PENDING).count();
        long acceptedCount = items.stream().filter(i -> i.getStatus() == TeamInvitation.InvitationStatus.ACCEPTED).count();
        long declinedCount = items.stream().filter(i -> i.getStatus() == TeamInvitation.InvitationStatus.REJECTED).count();

        section.totalValue.setText(String.valueOf(items.size()));
        section.pendingValue.setText(String.valueOf(pendingCount));
        section.acceptedValue.setText(String.valueOf(acceptedCount));
        section.declinedValue.setText(String.valueOf(declinedCount));

        String query = section.searchField.getText() == null ? "" : section.searchField.getText().trim().toLowerCase();
        String statusChoice = section.statusFilter.getValue();

        List<TeamInvitation> filtered = items.stream()
                .filter(inv -> matchesStatusFilter(inv, statusChoice))
                .filter(inv -> matchesSearch(inv, query, section.incoming))
                .sorted(invitationDisplayOrder())
                .toList();

        section.cardsContainer.getChildren().clear();
        if (filtered.isEmpty()) {
            boolean hasAny = !items.isEmpty();
            section.cardsContainer.getChildren().add(buildEmptyState(section.incoming, hasAny));
            return;
        }

        for (TeamInvitation inv : filtered) {
            section.cardsContainer.getChildren().add(buildInvitationCard(inv, section.incoming));
        }
    }

    private Comparator<TeamInvitation> invitationDisplayOrder() {
        return Comparator
                .comparingInt((TeamInvitation inv) -> inv.getStatus() == TeamInvitation.InvitationStatus.PENDING ? 0 : 1)
                .thenComparing(TeamInvitation::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Comparator.comparingLong(TeamInvitation::getId).reversed());
    }

    private boolean matchesStatusFilter(TeamInvitation inv, String filter) {
        if (filter == null || "All".equals(filter)) {
            return true;
        }
        return switch (filter) {
            case "Pending" -> inv.getStatus() == TeamInvitation.InvitationStatus.PENDING;
            case "Accepted" -> inv.getStatus() == TeamInvitation.InvitationStatus.ACCEPTED;
            case "Declined" -> inv.getStatus() == TeamInvitation.InvitationStatus.REJECTED;
            case "Cancelled" -> inv.getStatus() == TeamInvitation.InvitationStatus.CANCELLED;
            default -> true;
        };
    }

    private boolean matchesSearch(TeamInvitation inv, String query, boolean incoming) {
        if (query.isEmpty()) {
            return true;
        }
        String person = incoming ? safe(inv.getSenderName()) : safe(inv.getRecipientName());
        return safe(inv.getProjectTitle()).toLowerCase().contains(query)
                || person.toLowerCase().contains(query)
                || safe(inv.getProposedRole()).toLowerCase().contains(query)
                || safe(inv.getMessage()).toLowerCase().contains(query);
    }

    private Node buildInvitationCard(TeamInvitation inv, boolean incoming) {
        boolean isPending = inv.getStatus() == TeamInvitation.InvitationStatus.PENDING;
        VBox card = new VBox(12);
        card.getStyleClass().add(isPending ? "invitation-card-pending" : "invitation-card");
        card.getProperties().put("invitationId", inv.getId());

        // 1. Header: Project Name + Status Badge
        Label projectLabel = new Label(safe(inv.getProjectTitle()));
        projectLabel.getStyleClass().add("invitation-project-title");
        projectLabel.setWrapText(true);
        HBox.setHgrow(projectLabel, Priority.ALWAYS);

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);

        Label statusBadge = buildStatusBadge(inv.getStatus());
        HBox header = new HBox(12, projectLabel, headerSpacer, statusBadge);
        header.setAlignment(Pos.CENTER_LEFT);

        // 2. Person & Match-Fit Metadata
        String personTitle = incoming
                ? "From " + safe(inv.getSenderName())
                : "To " + safe(inv.getRecipientName());
        Label personLabel = new Label(personTitle);
        personLabel.getStyleClass().add("invitation-person-name");

        Label roleLabel = new Label("Role: " + safe(inv.getProposedRole()));
        roleLabel.getStyleClass().add("invitation-role-label");
        roleLabel.setWrapText(true);

        VBox personInfo = new VBox(3, personLabel, roleLabel);
        HBox.setHgrow(personInfo, Priority.ALWAYS);

        double fitScore = Math.max(0.0, Math.min(100.0, inv.getMatchScoreSnapshot()));
        Label fitLabel = new Label(String.format("Match Fit: %.1f%%", fitScore));
        fitLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");

        ProgressBar fitBar = new ProgressBar(fitScore / 100.0);
        fitBar.getStyleClass().add("match-progress-bar");
        fitBar.setPrefWidth(150);
        fitBar.setPrefHeight(8);
        fitBar.setMinHeight(8);
        fitBar.setMaxHeight(8);

        VBox fitBox = new VBox(4, fitLabel, fitBar);
        fitBox.setAlignment(Pos.CENTER_RIGHT);

        HBox metaRow = new HBox(16, personInfo, fitBox);
        metaRow.setAlignment(Pos.CENTER_LEFT);

        // 3. Message Section with Show more / Show less
        Node messageBox = buildMessageSection(inv.getMessage());

        // 4. Footer: Timestamp + Actions
        HBox footer = buildCardFooter(inv, incoming);

        card.getChildren().addAll(header, metaRow, messageBox, footer);
        return card;
    }

    private Label buildStatusBadge(TeamInvitation.InvitationStatus status) {
        Label badge = new Label();
        switch (status) {
            case PENDING -> {
                badge.setText("Pending");
                badge.getStyleClass().add("status-pill-warn");
            }
            case ACCEPTED -> {
                badge.setText("Accepted");
                badge.getStyleClass().add("status-pill-ok");
            }
            case REJECTED -> {
                badge.setText("Declined");
                badge.getStyleClass().add("status-pill-err");
            }
            case CANCELLED -> {
                badge.setText("Cancelled");
                badge.getStyleClass().add("status-pill-muted");
            }
        }
        return badge;
    }

    private Node buildMessageSection(String rawMessage) {
        String message = rawMessage == null ? "" : rawMessage.trim();
        VBox box = new VBox(4);
        box.getStyleClass().add("invitation-message-box");

        if (message.isEmpty()) {
            Label emptyMsg = new Label("No personal message included.");
            emptyMsg.getStyleClass().add("muted-text");
            box.getChildren().add(emptyMsg);
            return box;
        }

        boolean needsTruncation = message.length() > MESSAGE_PREVIEW_LIMIT
                || message.chars().filter(ch -> ch == '\n').count() >= 3;

        Label msgLabel = new Label(needsTruncation ? truncatePreview(message) : message);
        msgLabel.getStyleClass().add("invitation-message-text");
        msgLabel.setWrapText(true);
        box.getChildren().add(msgLabel);

        if (needsTruncation) {
            String preview = msgLabel.getText();
            Button toggleBtn = new Button("Show more");
            toggleBtn.getStyleClass().add("link-button");
            toggleBtn.setOnAction(e -> {
                boolean expanding = "Show more".equals(toggleBtn.getText());
                msgLabel.setText(expanding ? message : preview);
                toggleBtn.setText(expanding ? "Show less" : "Show more");
            });
            box.getChildren().add(toggleBtn);
        }

        return box;
    }

    private String truncatePreview(String message) {
        String flattened = message.replaceAll("\\R+", " ").trim();
        if (flattened.length() <= MESSAGE_PREVIEW_LIMIT) {
            return flattened;
        }
        int cut = flattened.lastIndexOf(' ', MESSAGE_PREVIEW_LIMIT);
        if (cut < MESSAGE_PREVIEW_LIMIT / 2) {
            cut = MESSAGE_PREVIEW_LIMIT;
        }
        return flattened.substring(0, cut).trim() + "...";
    }

    private HBox buildCardFooter(TeamInvitation inv, boolean incoming) {
        String timeText;
        if (inv.getRespondedAt() != null && inv.getStatus() != TeamInvitation.InvitationStatus.PENDING) {
            timeText = "Updated " + DATE_FORMAT.format(inv.getRespondedAt());
        } else if (inv.getCreatedAt() != null) {
            timeText = "Sent " + DATE_FORMAT.format(inv.getCreatedAt());
        } else {
            timeText = "Invitation #" + inv.getId();
        }
        Label timeLabel = new Label(timeText);
        timeLabel.getStyleClass().add("muted-text");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox footer = new HBox(10, timeLabel, spacer);
        footer.setAlignment(Pos.CENTER_LEFT);

        String inFlight = processingActionByInvitationId.get(inv.getId());
        if (inv.getStatus() == TeamInvitation.InvitationStatus.PENDING) {
            if (incoming) {
                Button declineBtn = new Button("DECLINE".equals(inFlight) ? "Declining..." : "Decline");
                declineBtn.getStyleClass().add("danger-button");

                Button acceptBtn = new Button("ACCEPT".equals(inFlight) ? "Accepting..." : "Accept");
                acceptBtn.getStyleClass().add("success-button");

                boolean busy = inFlight != null;
                declineBtn.setDisable(busy);
                acceptBtn.setDisable(busy);

                acceptBtn.setOnAction(e -> respondAsync(inv, true));
                declineBtn.setOnAction(e -> respondAsync(inv, false));

                footer.getChildren().addAll(declineBtn, acceptBtn);
            } else {
                Button cancelBtn = new Button("CANCEL".equals(inFlight) ? "Cancelling..." : "Cancel Invitation");
                cancelBtn.getStyleClass().add("cancel-outline-button");
                cancelBtn.setDisable(inFlight != null);
                cancelBtn.setOnAction(e -> confirmAndCancel(inv));
                footer.getChildren().add(cancelBtn);
            }
        } else {
            String resolution = switch (inv.getStatus()) {
                case ACCEPTED -> incoming ? "You joined this project team" : "Candidate joined your team";
                case REJECTED -> incoming ? "You declined this invitation" : "Candidate declined";
                case CANCELLED -> "Invitation withdrawn";
                case PENDING -> "";
            };
            Label statusNote = new Label(resolution);
            statusNote.getStyleClass().add("muted-text");
            footer.getChildren().add(statusNote);
        }

        return footer;
    }

    private Node buildEmptyState(boolean incoming, boolean hasItemsBeforeFilter) {
        VBox empty = new VBox(8);
        empty.getStyleClass().add("empty-state-card");
        empty.setAlignment(Pos.CENTER);

        String heading;
        String detail;
        if (hasItemsBeforeFilter) {
            heading = "No matching invitations";
            detail = "Try clearing your search terms or switching the status filter to All.";
        } else if (incoming) {
            heading = "No incoming invitations yet";
            detail = "When project leads invite you to join their team, invitations will appear here for you to review.";
        } else {
            heading = "No sent invitations yet";
            detail = "Invite strong candidates from Matching & Greedy Team to start assembling your project team.";
        }

        Label titleLbl = new Label(heading);
        titleLbl.getStyleClass().add("section-title");
        Label detailLbl = new Label(detail);
        detailLbl.getStyleClass().add("muted-text");
        detailLbl.setWrapText(true);
        detailLbl.setMaxWidth(460);
        detailLbl.setAlignment(Pos.CENTER);

        empty.getChildren().addAll(titleLbl, detailLbl);
        return empty;
    }

    void respondAsync(TeamInvitation inv, boolean accept) {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null || inv == null) return;

        processingActionByInvitationId.put(inv.getId(), accept ? "ACCEPT" : "DECLINE");
        renderSectionCards(incomingSection);

        CompletableFuture.runAsync(() -> {
            if (accept) {
                context.getInvitationService().acceptInvitation(inv.getId(), current.getId());
            } else {
                context.getInvitationService().rejectInvitation(inv.getId(), current.getId());
            }
        }).whenComplete((ignored, error) -> Platform.runLater(() -> {
            processingActionByInvitationId.remove(inv.getId());
            if (error != null) {
                Throwable cause = error.getCause() != null ? error.getCause() : error;
                renderSectionCards(incomingSection);
                showToast("Action failed: " + cause.getMessage(), false);
            } else {
                context.getEventBus().publish(AppEventBus.EventType.INVITATIONS_UPDATED);
                context.getEventBus().publish(AppEventBus.EventType.PROJECTS_UPDATED);
                showToast(accept
                        ? "Accepted invitation to join " + inv.getProjectTitle() + "!"
                        : "Declined invitation from " + inv.getSenderName() + ".", true);
            }
        }));
    }

    private void confirmAndCancel(TeamInvitation inv) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Cancel Invitation");
        confirm.setHeaderText("Cancel invitation to " + safe(inv.getRecipientName()) + "?");
        confirm.setContentText("This will withdraw the pending invitation for '" + safe(inv.getProjectTitle()) + "'.");
        ButtonType confirmType = new ButtonType("Cancel Invitation", ButtonBar.ButtonData.OK_DONE);
        ButtonType keepType = new ButtonType("Keep Pending", ButtonBar.ButtonData.CANCEL_CLOSE);
        confirm.getButtonTypes().setAll(confirmType, keepType);

        confirm.showAndWait().ifPresent(choice -> {
            if (choice == confirmType) {
                cancelAsync(inv);
            }
        });
    }

    void cancelAsync(TeamInvitation inv) {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null || inv == null) return;

        processingActionByInvitationId.put(inv.getId(), "CANCEL");
        renderSectionCards(sentSection);

        CompletableFuture.runAsync(() ->
                context.getInvitationService().cancelInvitation(inv.getId(), current.getId()))
                .whenComplete((ignored, error) -> Platform.runLater(() -> {
                    processingActionByInvitationId.remove(inv.getId());
                    if (error != null) {
                        Throwable cause = error.getCause() != null ? error.getCause() : error;
                        renderSectionCards(sentSection);
                        showToast("Failed to cancel invitation: " + cause.getMessage(), false);
                    } else {
                        context.getEventBus().publish(AppEventBus.EventType.INVITATIONS_UPDATED);
                        showToast("Cancelled invitation to " + inv.getRecipientName() + ".", true);
                    }
                }));
    }

    public void refresh() {
        Student current = context.getEventBus().getCurrentStudent();
        if (current == null || incomingSection == null || sentSection == null) return;
        try {
            incomingSection.allItems = new ArrayList<>(
                    context.getInvitationService().getIncomingInvitations(current.getId()));
            sentSection.allItems = new ArrayList<>(
                    context.getInvitationService().getSentInvitations(current.getId()));

            renderSectionCards(incomingSection);
            renderSectionCards(sentSection);
        } catch (Exception ex) {
            showToast("Failed to refresh invitations: " + ex.getMessage(), false);
        }
    }

    private HBox buildToastBanner() {
        toastLabel = new Label();
        toastLabel.setWrapText(true);
        toastLabel.setMaxWidth(360);
        toastLabel.setStyle("-fx-font-weight: 600; -fx-font-size: 13px;");

        Button closeBtn = new Button("×");
        closeBtn.setStyle("-fx-background-color: transparent; -fx-font-weight: bold; -fx-cursor: hand; -fx-padding: 0 4;");
        closeBtn.setOnAction(e -> {
            toastBanner.setVisible(false);
            toastBanner.setManaged(false);
        });

        HBox banner = new HBox(10, toastLabel, closeBtn);
        banner.setAlignment(Pos.CENTER_LEFT);
        banner.setMaxHeight(HBox.USE_PREF_SIZE);
        banner.setMaxWidth(420);
        banner.setVisible(false);
        banner.setManaged(false);
        return banner;
    }

    private void showToast(String message, boolean success) {
        if (toastBanner == null) return;
        Runnable action = () -> {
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
            toastTimer.setOnFinished(e -> {
                toastBanner.setVisible(false);
                toastBanner.setManaged(false);
            });
            toastTimer.play();
        };
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static class TabSection {
        final boolean incoming;
        VBox root;
        Label totalValue;
        Label pendingValue;
        Label acceptedValue;
        Label declinedValue;
        TextField searchField;
        ComboBox<String> statusFilter;
        VBox cardsContainer;
        List<TeamInvitation> allItems = List.of();

        TabSection(boolean incoming) {
            this.incoming = incoming;
        }
    }
}
