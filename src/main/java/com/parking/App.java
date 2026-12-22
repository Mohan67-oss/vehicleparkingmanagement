package com.parking;

import javafx.animation.Timeline;
import javafx.animation.KeyFrame;
import org.mindrot.jbcrypt.BCrypt;
import javafx.application.Application;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.stage.FileChooser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import java.sql.*;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

public class App extends Application {

    private final ObservableList<VehicleRow> vehicleList = FXCollections.observableArrayList();
    private final TableView<VehicleRow> vehicleTable = new TableView<>();
    private final TextField vehicleNumber = new TextField();
    private final ComboBox<String> vehicleType = new ComboBox<>();

    private final Label totalLabel = new Label("0");
    private final Label occupiedLabel = new Label("0");
    private final Label availableLabel = new Label("0");
    private final Label revenueLabel = new Label("₹0");
    private final Label pageTitle = new Label("Dashboard");

    private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");
    private final Map<String, Integer> rates = new HashMap<>();
    private BorderPane root;
    private Stage primaryStage;
    private int loggedInAdminId = -1;
    private String loggedInUsername = "";
    private VBox contentArea;
    private Timeline slotRefreshTimeline;

    private static final String NAV_STYLE =
            "-fx-background-color: transparent; -fx-text-fill: #CBD5E1;" +
            "-fx-font-size: 13px; -fx-font-weight: 600; -fx-alignment: CENTER_LEFT;" +
            "-fx-padding: 13 16; -fx-background-radius: 9; -fx-cursor: hand;";
    private static final String NAV_ACTIVE =
            "-fx-background-color: #243B63; -fx-text-fill: white;" +
            "-fx-font-size: 13px; -fx-font-weight: 700; -fx-alignment: CENTER_LEFT;" +
            "-fx-padding: 13 16; -fx-background-radius: 9; -fx-cursor: hand;";

    @Override
    public void start(Stage stage) {
        rates.put("Two-wheeler", 10);
        rates.put("Car", 20);
        rates.put("Heavy vehicle", 40);

        primaryStage = stage;

        if (!Database.testConnection()) {
            showAlert(Alert.AlertType.ERROR, "Database connection failed",
                "Check MySQL server and Database.java credentials.");
            return;
        }

        showLogin();
    }

    private void showLogin() {
        Label logo = new Label("P");
        logo.setStyle(
            "-fx-background-color: #2F80ED;" +
            "-fx-text-fill: white;" +
            "-fx-font-size: 30px;" +
            "-fx-font-weight: bold;" +
            "-fx-padding: 12 22;" +
            "-fx-background-radius: 12;"
        );

        Label title = new Label("Welcome to ParkEase");
        title.setStyle(
             "-fx-font-size: 25px;" +
             "-fx-font-weight: bold;" +
             "-fx-text-fill: #172B4D;"
        );

        Label subtitle = new Label("Administrator Login");
        subtitle.setStyle("-fx-text-fill: #8290A5;");

        TextField username = new TextField();
        username.setPromptText("Enter username");
        styleInput(username);

        PasswordField password = new PasswordField();
        password.setPromptText("Enter password");
        styleInput(password);

        Label error = new Label();
        error.setStyle("-fx-text-fill: #DC2626;");

        Button login = primaryButton("Login to Dashboard");
        login.setMaxWidth(Double.MAX_VALUE);

        login.setOnAction(e ->
            authenticate(username.getText().trim(),
                     password.getText(),
                     error)
        );

        password.setOnAction(e -> login.fire());

        VBox card = new VBox(16,
            logo,
            title,
            subtitle,
            fieldLabel("Username"),
            username,
            fieldLabel("Password"),
            password,
            error,
            login
        );

        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(35));
        card.setMaxWidth(390);
        card.setStyle(
            "-fx-background-color: white;" +
            "-fx-background-radius: 18;" +
            "-fx-border-color: #E7EDF5;" +
            "-fx-border-radius: 18;"
        );

        StackPane background = new StackPane(card);
        background.setStyle("-fx-background-color: #F4F7FB;");

        Scene scene = new Scene(background, 1000, 700);

        primaryStage.setTitle("ParkEase | Admin Login");
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    
private void authenticate(String username, String password, Label error) {

    String sql = "SELECT admin_id, username, password FROM admins WHERE username = ?";

    try (Connection con = Database.getConnection();
         PreparedStatement ps = con.prepareStatement(sql)) {

        ps.setString(1, username);

        try (ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {

                String storedHash = rs.getString("password");

                if (verifyPassword(password, storedHash)) {

                    loggedInAdminId = rs.getInt("admin_id");
                    loggedInUsername = rs.getString("username");

                    error.setText("");

                    showMainDashboard();

                } else {
                    error.setText("Invalid username or password.");
                }

            } else {
                error.setText("Invalid username or password.");
            }
        }

    } catch (SQLException e) {
        error.setText("Login failed: " + e.getMessage());
        e.printStackTrace();
    }
}

    private void showMainDashboard() {

        root = new BorderPane();
        root.setStyle("-fx-background-color: #F4F7FB;");

        VBox sidebar = buildSidebar();
        root.setLeft(sidebar);

        VBox topbar = buildTopbar();
        Button logoutButton = new Button("Logout");

        logoutButton.setStyle(
            "-fx-background-color: #FEE2E2;" +
            "-fx-text-fill: #B91C1C;" +
            "-fx-font-weight: bold;" +
            "-fx-padding: 9 18;" +
            "-fx-background-radius: 8;" +
            "-fx-cursor: hand;"
        );

        logoutButton.setOnAction(e -> logout());
        root.setTop(topbar);

        contentArea = new VBox();
        contentArea.setPadding(new Insets(26));
        contentArea.setSpacing(20);
        root.setCenter(contentArea);

        showDashboard();
        refreshData();

        Scene scene = new Scene(root, 1320, 820);

        primaryStage.setTitle("ParkEase | Vehicle Parking Management");
        primaryStage.setMinWidth(1080);
        primaryStage.setMinHeight(700);
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    private VBox buildSidebar() {
        VBox side = new VBox(18);
        side.setPadding(new Insets(26, 16, 22, 16));
        side.setPrefWidth(238);
        side.setStyle("-fx-background-color: #14243D;");

        HBox brand = new HBox(11);
        brand.setAlignment(Pos.CENTER_LEFT);
        Label logo = new Label("P");
        logo.setStyle("-fx-background-color: #2F80ED; -fx-text-fill: white; -fx-font-size: 20px;" +
                "-fx-font-weight: bold; -fx-alignment: center; -fx-min-width: 40px;" +
                "-fx-min-height: 40px; -fx-background-radius: 12;");
        VBox brandText = new VBox(2);
        Label name = new Label("ParkEase");
        name.setStyle("-fx-text-fill: white; -fx-font-size: 19px; -fx-font-weight: bold;");
        Label sub = new Label("PARKING MANAGEMENT");
        sub.setStyle("-fx-text-fill: #8FA3BF; -fx-font-size: 9px; -fx-font-weight: bold;");
        brandText.getChildren().addAll(name, sub);
        brand.getChildren().addAll(logo, brandText);

        Label menuLabel = new Label("WORKSPACE");
        menuLabel.setStyle("-fx-text-fill: #7186A5; -fx-font-size: 10px; -fx-font-weight: bold;");
        VBox nav = new VBox(7);
        Button dashboard = navButton("▦    Dashboard", true);
        Button slots = navButton("▤    Parking Slots", false);
        Button active = navButton("▣    Active Vehicles", false);
        Button payments = navButton("₹    Payment History", false);
        Button reports = navButton("▤    Reports & Analytics", false);
        dashboard.setOnAction(e -> { setActiveNav(nav, dashboard); showDashboard(); });
        slots.setOnAction(e -> { setActiveNav(nav, slots); showSlots(); });
        active.setOnAction(e -> { setActiveNav(nav, active); showActiveVehicles(); });
        payments.setOnAction(e -> { setActiveNav(nav, payments); showPayments(); });
        reports.setOnAction(e -> {
            setActiveNav(nav, reports);
            showReports();
        });
        nav.getChildren().addAll(dashboard, slots, active, payments, reports);

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        VBox status = new VBox(6);
        status.setPadding(new Insets(14));
        status.setStyle("-fx-background-color: #1D3354; -fx-background-radius: 12;");
        Label statusTitle = new Label("SYSTEM STATUS");
        statusTitle.setStyle("-fx-text-fill: #91A6C4; -fx-font-size: 9px; -fx-font-weight: bold;");
        Label statusText = new Label("●  Database connected");
        statusText.setStyle("-fx-text-fill: #86EFAC; -fx-font-size: 11px; -fx-font-weight: bold;");
        status.getChildren().addAll(statusTitle, statusText);

        Label version = new Label("ParkEase  •  Student Edition");
        version.setStyle("-fx-text-fill: #7186A5; -fx-font-size: 10px;");
        side.getChildren().addAll(brand, new Separator(), menuLabel, nav, spacer, status, version);
        return side;
    }

    private Button navButton(String text, boolean active) {
        Button button = new Button(text);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setStyle(active ? NAV_ACTIVE : NAV_STYLE);
        return button;
    }

    private void setActiveNav(VBox nav, Button selected) {
        for (javafx.scene.Node node : nav.getChildren()) {
            if (node instanceof Button button) {
                button.setStyle(button == selected ? NAV_ACTIVE : NAV_STYLE);
            }
        }
    }

    private VBox buildTopbar() {
        VBox wrapper = new VBox();
        wrapper.setStyle("-fx-background-color: white; -fx-border-color: #E6ECF3; -fx-border-width: 0 0 1 0;");
        HBox bar = new HBox();
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(17, 28, 17, 28));
        VBox heading = new VBox(3);
        pageTitle.setStyle("-fx-font-size: 19px; -fx-font-weight: bold; -fx-text-fill: #172B4D;");
        Label subtitle = new Label("Monitor your parking facility in one place");
        subtitle.setStyle("-fx-font-size: 11px; -fx-text-fill: #8290A5;");
        heading.getChildren().addAll(pageTitle, subtitle);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label admin = new Label("●  ADMINISTRATOR");
        Button logoutButton = new Button("Logout");

        logoutButton.setStyle(
            "-fx-background-color: #FEE2E2;" +
            "-fx-text-fill: #B91C1C;" +
            "-fx-font-weight: bold;" +
            "-fx-padding: 9 18;" +
            "-fx-background-radius: 8;" +
            "-fx-cursor: hand;"
        );

        logoutButton.setOnAction(e -> logout());
        admin.setStyle("-fx-text-fill: #315D91; -fx-font-size: 10px; -fx-font-weight: bold;" +
                "-fx-background-color: #EEF5FF; -fx-padding: 9 13; -fx-background-radius: 20;");
        bar.getChildren().addAll(
            heading,
            spacer,
            admin,
            logoutButton
        );
        wrapper.getChildren().add(bar);
        return wrapper;
    }

    private void setPage(String title) {
        pageTitle.setText(title);
        contentArea.getChildren().clear();

        if (slotRefreshTimeline != null) {
            slotRefreshTimeline.stop();
            slotRefreshTimeline = null;
        }
    }

    private void showDashboard() {
        setPage("Dashboard");
        Label welcome = new Label("Parking overview");
        welcome.setStyle("-fx-font-size: 23px; -fx-font-weight: bold; -fx-text-fill: #172B4D;");
        Label hint = muted("Here's what's happening at your facility today.");

        HBox metrics = new HBox(15,
                metricCard("TOTAL SLOTS", totalLabel, "All registered spaces", "#EAF2FF", "#2864B4"),
                metricCard("OCCUPIED", occupiedLabel, "Currently in use", "#FFF4E5", "#C47A17"),
                metricCard("AVAILABLE", availableLabel, "Ready for parking", "#E9F8F0", "#16845B"),
                metricCard("TODAY'S REVENUE", revenueLabel, "Payments received", "#F0EDFF", "#6952B8"));
        for (javafx.scene.Node n : metrics.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        HBox work = new HBox(18);
        VBox registration = buildRegistrationCard();
        VBox active = buildActiveCard();
        HBox.setHgrow(active, Priority.ALWAYS);
        work.getChildren().addAll(registration, active);
        VBox.setVgrow(work, Priority.ALWAYS);

        contentArea.getChildren().addAll(welcome, hint, metrics, work);
    }

    private VBox metricCard(String title, Label value, String note, String bg, String accent) {
        Label cap = new Label(title);
        cap.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #7D8BA0;");
        value.setStyle("-fx-font-size: 27px; -fx-font-weight: bold; -fx-text-fill: #172B4D;");
        Label detail = muted(note);
        VBox card = new VBox(9, cap, value, detail);
        card.setPadding(new Insets(19));
        card.setMinHeight(122);
        card.setStyle("-fx-background-color: white; -fx-background-radius: 13;" +
                "-fx-border-color: #E7EDF5; -fx-border-radius: 13;");
        return card;
    }

    private VBox buildRegistrationCard() {
        Label title = sectionTitle("Register vehicle");
        Label desc = muted("Create a new parking entry");
        vehicleNumber.setPromptText("e.g. KA01AB1234");
        styleInput(vehicleNumber);
        vehicleType.getItems().setAll("Two-wheeler", "Car", "Heavy vehicle");
        vehicleType.setPromptText("Choose vehicle category");
        styleInput(vehicleType);

        Button register = primaryButton("+  Register vehicle");
        register.setMaxWidth(Double.MAX_VALUE);
        register.setOnAction(e -> registerVehicle());

        Label rateInfo = muted("Hourly rates: Two-wheeler ₹10  •  Car ₹20  •  Heavy ₹40");
        rateInfo.setWrapText(true);
        VBox card = new VBox(12, title, desc, fieldLabel("Vehicle number"), vehicleNumber,
                fieldLabel("Vehicle type"), vehicleType, register, new Separator(), rateInfo);
        card.setPadding(new Insets(22));
        card.setPrefWidth(285);
        card.setMinWidth(260);
        card.setStyle(cardStyle());
        return card;
    }

    private VBox buildActiveCard() {
        Label title = sectionTitle("Currently parked");
        Label desc = muted("Vehicles currently occupying a parking slot");
        configureVehicleTable();
        Button exit = dangerButton("Vehicle exit & generate bill");
        exit.setOnAction(e -> exitVehicle());
        Button refresh = secondaryButton("↻  Refresh");
        refresh.setOnAction(e -> refreshData());
        HBox actions = new HBox(10, exit, refresh);
        VBox box = new VBox(12, new HBoxWithSpacer(title, desc), vehicleTable, actions);
        box.setPadding(new Insets(22));
        box.setStyle(cardStyle());
        VBox.setVgrow(vehicleTable, Priority.ALWAYS);
        return box;
    }

    // A compact heading row used in the active-vehicles panel.
    private static class HBoxWithSpacer extends HBox {
        HBoxWithSpacer(Label title, Label subtitle) {
            super(2);
            VBox labels = new VBox(4, title, subtitle);
            getChildren().add(labels);
        }
    }

    private void configureVehicleTable() {
        if (!vehicleTable.getColumns().isEmpty()) return;
        TableColumn<VehicleRow, String> number = new TableColumn<>("VEHICLE NUMBER");
        number.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().vehicleNumber));
        TableColumn<VehicleRow, String> type = new TableColumn<>("CATEGORY");
        type.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().vehicleType));
        TableColumn<VehicleRow, String> slot = new TableColumn<>("SLOT");
        slot.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().slotNumber));
        TableColumn<VehicleRow, String> time = new TableColumn<>("ENTRY TIME");
        time.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().entryTime.format(formatter)));
        vehicleTable.getColumns().addAll(number, type, slot, time);
        vehicleTable.setItems(vehicleList);
        vehicleTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        vehicleTable.setPlaceholder(new Label("No vehicles are currently parked."));
        vehicleTable.setStyle("-fx-background-color: white; -fx-border-color: #E8EDF4; -fx-border-radius: 8;");
        vehicleTable.setPrefHeight(390);
    }

    private void showActiveVehicles() {
        setPage("Active Vehicles");
        Label title = sectionTitle("Active vehicle register");
        Label desc = muted("Select a vehicle row to process its exit and calculate the parking fee.");
        configureVehicleTable();
        Button exit = dangerButton("Vehicle exit & generate bill");
        exit.setOnAction(e -> exitVehicle());
        Button refresh = secondaryButton("↻  Refresh list");
        refresh.setOnAction(e -> refreshData());
        VBox card = new VBox(14, title, desc, vehicleTable, new HBox(10, exit, refresh));
        card.setPadding(new Insets(22));
        card.setStyle(cardStyle());
        VBox.setVgrow(vehicleTable, Priority.ALWAYS);
        contentArea.getChildren().add(card);
        VBox.setVgrow(card, Priority.ALWAYS);
    }

    
    private void showSlots() {
        setPage("Parking Slots");

        Label title = sectionTitle("Parking space availability");
        Label desc = muted(
          "Green indicates available spaces; amber indicates occupied spaces."
        );

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(10, 0, 10, 0));

        int available = 0;
        int occupied = 0;
        int twoWheelerAvailable = 0;
        int twoWheelerOccupied = 0;

        int carAvailable = 0;
        int carOccupied = 0;

        int heavyAvailable = 0;
        int heavyOccupied = 0;

        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(
                 "SELECT slot_number, vehicle_type, status " +
                 "FROM parking_slots ORDER BY slot_number");
            ResultSet rs = ps.executeQuery()) {

          int i = 0;

        while (rs.next()) {
            String slot = rs.getString("slot_number");
            String type = rs.getString("vehicle_type");
            boolean free = "AVAILABLE".equalsIgnoreCase(
                rs.getString("status")
            );

            if (free) {
                available++;
            } else {
                occupied++;
            }

            if (type.equalsIgnoreCase("Two-wheeler")) {
                if (free) {
                    twoWheelerAvailable++;
                } else {
                    twoWheelerOccupied++;
                }
            }
            else if (type.equalsIgnoreCase("Car")) {
                if (free) {
                    carAvailable++;
                } else {
                    carOccupied++;
                }
            }
            else if (type.equalsIgnoreCase("Heavy vehicle")) {
                if (free) {
                    heavyAvailable++;
                } else {
                    heavyOccupied++;
                }
            }

            VBox tile = new VBox(7);
            tile.setAlignment(Pos.CENTER);
            tile.setPadding(new Insets(16));
            tile.setMinWidth(145);

            tile.setStyle(
                "-fx-background-color: " +
                (free ? "#EAF8F0" : "#FFF3E3") +
                "; -fx-border-color: " +
                (free ? "#B7E5C9" : "#F4D2A5") +
                "; -fx-border-radius: 11;" +
                " -fx-background-radius: 11;"
            );

            Label icon = new Label("P");
            icon.setStyle(
                "-fx-font-size: 17px;" +
                " -fx-font-weight: bold;" +
                " -fx-text-fill: " +
                (free ? "#16845B" : "#B7791F") + ";"
            );

            Label slotName = new Label(slot);
            slotName.setStyle(
                "-fx-font-size: 16px;" +
                " -fx-font-weight: bold;" +
                " -fx-text-fill: #172B4D;"
            );

            Label category = new Label(type);
            category.setStyle(
                "-fx-font-size: 10px;" +
                " -fx-text-fill: #738198;"
            );

            Label state = new Label(
                free ? "AVAILABLE" : "OCCUPIED"
            );
            state.setStyle(
                "-fx-font-size: 9px;" +
                " -fx-font-weight: bold;" +
                " -fx-text-fill: " +
                (free ? "#16845B" : "#B7791F") + ";"
            );

            tile.getChildren().addAll(
                icon, slotName, category, state
            );

            grid.add(tile, i % 5, i / 5);
            i++;
        }

        if (i == 0) {
            grid.add(
                muted("No parking slots found. Run your database schema first."),
                0, 0
            );
        }

    } catch (SQLException e) {
        showAlert(
            Alert.AlertType.ERROR,
            "Could not load parking slots",
            e.getMessage()
        );
        return;
    }

    int total = available + occupied;

    double occupancy = total == 0
            ? 0
            : (double) occupied / total;

    String occupancyText = String.format(
        "%.1f%%", occupancy * 100
    );

    Label totalLabel = new Label("Total Slots: " + total);
    totalLabel.setStyle(
        "-fx-text-fill: #172B4D;" +
        " -fx-font-weight: bold;" +
        " -fx-font-size: 13px;"
    );
    Label availableLabel = new Label(
        "Available: " + available
    );
    availableLabel.setStyle(
        "-fx-text-fill: #16845B;" +
        " -fx-font-weight: bold;" +
        " -fx-font-size: 13px;"
    );

    Label occupiedLabel = new Label(
        "Occupied: " + occupied
    );
    occupiedLabel.setStyle(
        "-fx-text-fill: #B7791F;" +
        " -fx-font-weight: bold;" +
        " -fx-font-size: 13px;"
    );

    Button refreshButton = new Button("↻ Refresh Slots");
    refreshButton.setStyle(
        "-fx-background-color: #172B4D;" +
        " -fx-text-fill: white;" +
        " -fx-font-weight: bold;" +
        " -fx-padding: 9 18;" +
        " -fx-background-radius: 8;" +
        " -fx-cursor: hand;"
    );

    refreshButton.setOnAction(e -> showSlots());

    HBox statusBar = new HBox(
      20, totalLabel, availableLabel, occupiedLabel, refreshButton
    );
    statusBar.setAlignment(Pos.CENTER_LEFT);
    statusBar.setPadding(new Insets(10, 0, 10, 0));

    ScrollPane scroll = new ScrollPane(grid);
    scroll.setFitToWidth(true);
    scroll.setStyle(
        "-fx-background: transparent;" +
        " -fx-background-color: transparent;"
    );

    ProgressBar occupancyBar = new ProgressBar(occupancy);
    occupancyBar.setPrefWidth(220);
    occupancyBar.setMaxWidth(Double.MAX_VALUE);
    occupancyBar.setStyle(
     "-fx-accent: #2563EB;"
    );

    Label occupancyLabel = new Label(
        "Occupied: " + occupancyText
    );

    occupancyLabel.setStyle(
        "-fx-text-fill: #2563EB;" +
        " -fx-font-weight: bold;"
    );

    Label utilizationTitle = new Label("Parking Utilization");
    utilizationTitle.setStyle(
        "-fx-text-fill: #172B4D;" +
        " -fx-font-weight: bold;"
    );

    HBox utilizationBar = new HBox(
      12, utilizationTitle, occupancyBar, occupancyLabel
    );

    Label twoWheelerLabel = new Label(
        "Two-wheelers: " + twoWheelerAvailable +
        " Available | " + twoWheelerOccupied + " Occupied"
    );

    Label carLabel = new Label(
        "Cars: " + carAvailable +
        " Available | " + carOccupied + " Occupied"
    );

    Label heavyLabel = new Label(
        "Heavy Vehicles: " + heavyAvailable +
        " Available | " + heavyOccupied + " Occupied"
    );

    twoWheelerLabel.setStyle(
      "-fx-font-weight: bold; -fx-text-fill: #16845B;"
    );

    carLabel.setStyle(
      "-fx-font-weight: bold; -fx-text-fill: #2563EB;"
    );

    heavyLabel.setStyle(
      "-fx-font-weight: bold; -fx-text-fill: #B7791F;"
    );

    VBox categoryStats = new VBox(
      12,
      twoWheelerLabel,
      carLabel,
      heavyLabel
    );

    utilizationBar.setAlignment(Pos.CENTER_LEFT);

    HBox.setHgrow(occupancyBar, Priority.ALWAYS);

    VBox card = new VBox(
        12, title, desc, statusBar, utilizationBar, categoryStats, scroll
    );

    card.setPadding(new Insets(22));
    card.setStyle(cardStyle());

    VBox.setVgrow(scroll, Priority.ALWAYS);

    contentArea.getChildren().add(card);
    VBox.setVgrow(card, Priority.ALWAYS);
}


    private void showPayments() {
        setPage("Payment History");
        Label title = sectionTitle("Recent payments");
        Label desc = muted("Parking payments recorded in the MySQL database.");
        TableView<PaymentRow> payments = new TableView<>();
        TableColumn<PaymentRow, String> vehicle = new TableColumn<>("VEHICLE");
        vehicle.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().vehicle));
        TableColumn<PaymentRow, String> hours = new TableColumn<>("BILLED HOURS");
        hours.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().hours));
        TableColumn<PaymentRow, String> amount = new TableColumn<>("AMOUNT");
        amount.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().amount));
        TableColumn<PaymentRow, String> time = new TableColumn<>("PAYMENT TIME");
        time.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().time));
        payments.getColumns().addAll(vehicle, hours, amount, time);
        payments.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        ObservableList<PaymentRow> rows = FXCollections.observableArrayList();
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT v.vehicle_number, p.duration_hours, p.amount, p.payment_time " +
                     "FROM payments p JOIN vehicles v ON p.vehicle_id=v.vehicle_id " +
                     "ORDER BY p.payment_time DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(new PaymentRow(rs.getString(1), rs.getString(2),
                        "₹" + rs.getBigDecimal(3).toPlainString(),
                        rs.getTimestamp(4).toLocalDateTime().format(formatter)));
            }
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Could not load payment history", e.getMessage());
        }
        payments.setItems(rows);
        payments.setPlaceholder(new Label("No payment records found yet."));
        payments.setPrefHeight(520);
        VBox card = new VBox(14, title, desc, payments);
        card.setPadding(new Insets(22));
        card.setStyle(cardStyle());
        contentArea.getChildren().add(card);
        VBox.setVgrow(card, Priority.ALWAYS);
    }

    

private void showReports() {
    setPage("Reports & Analytics");

    Label title = sectionTitle("Parking Reports & Analytics");
    Label desc = muted(
        "Summary of revenue and parking activity from your database."
    );

    long totalPayments = 0;
    long totalHours = 0;
    double totalRevenue = 0;
    double averagePayment = 0;

    String sql =
        "SELECT COUNT(*), " +
        "COALESCE(SUM(duration_hours), 0), " +
        "COALESCE(SUM(amount), 0), " +
        "COALESCE(AVG(amount), 0) " +
        "FROM payments";

    try (Connection con = Database.getConnection();
         PreparedStatement ps = con.prepareStatement(sql);
         ResultSet rs = ps.executeQuery()) {

        if (rs.next()) {
            totalPayments = rs.getLong(1);
            totalHours = rs.getLong(2);
            totalRevenue = rs.getDouble(3);
            averagePayment = rs.getDouble(4);
        }

    } catch (SQLException e) {
        showAlert(
            Alert.AlertType.ERROR,
            "Reports error",
            e.getMessage()
        );
        return;
    }

    String[] headings = {
        "Total Revenue",
        "Completed Payments",
        "Total Parking Hours",
        "Average Payment"
    };

    Label[] values = {
        new Label(String.format("₹%.2f", totalRevenue)),
        new Label(String.valueOf(totalPayments)),
        new Label(String.valueOf(totalHours)),
        new Label(String.format("₹%.2f", averagePayment))
    };

    GridPane statsGrid = new GridPane();
    statsGrid.setHgap(15);
    statsGrid.setVgap(15);

    for (int i = 0; i < 4; i++) {
        Label heading = new Label(headings[i]);
        heading.setStyle(
            "-fx-text-fill: #738198;" +
            " -fx-font-size: 12px;"
        );

        values[i].setStyle(
            "-fx-font-size: 23px;" +
            " -fx-font-weight: bold;" +
            " -fx-text-fill: #172B4D;"
        );

        VBox statCard = new VBox(12, heading, values[i]);
        statCard.setPadding(new Insets(22));
        statCard.setMinWidth(200);

        statCard.setStyle(
            "-fx-background-color: #F4F7FC;" +
            " -fx-background-radius: 12;" +
            " -fx-border-color: #E2E8F0;" +
            " -fx-border-radius: 12;"
        );

        statsGrid.add(statCard, i % 2, i / 2);
    }

    Button dailyButton = new Button("View Daily Revenue Report");
    dailyButton.setOnAction(e -> showDailyReport());
    dailyButton.setStyle(
        "-fx-background-color: #172B4D;" +
        " -fx-text-fill: white;" +
        " -fx-font-weight: bold;" +
        " -fx-padding: 10 18;" +
        " -fx-background-radius: 8;"
    );

    Button monthlyButton = new Button("View Monthly Revenue Report");
    monthlyButton.setOnAction(e -> showMonthlyReport());
    monthlyButton.setStyle(
        "-fx-background-color: #2563EB;" +
        " -fx-text-fill: white;" +
        " -fx-font-weight: bold;" +
        " -fx-padding: 10 18;" +
        " -fx-background-radius: 8;"
    );

    Button exportPaymentsButton = new Button("Export Payment History CSV");
    exportPaymentsButton.setOnAction(e -> exportPaymentHistoryCsv());
    exportPaymentsButton.setStyle(
        "-fx-background-color: #16845B;" +
        " -fx-text-fill: white;" +
        " -fx-font-weight: bold;" +
        " -fx-padding: 10 18;" +
        " -fx-background-radius: 8;"
    );

    Button exportMonthlyButton = new Button("Export Monthly Revenue CSV");
    exportMonthlyButton.setOnAction(e -> exportMonthlyRevenueCsv());
    exportMonthlyButton.setStyle(
        "-fx-background-color: #7C3AED;" +
        " -fx-text-fill: white;" +
        " -fx-font-weight: bold;" +
        " -fx-padding: 10 18;" +
        " -fx-background-radius: 8;"
    );

    HBox reportButtons = new HBox(
        12, dailyButton, monthlyButton
    );

    HBox exportButtons = new HBox(
        12, exportPaymentsButton, exportMonthlyButton
    );

    VBox card = new VBox(
        18,
        title,
        desc,
        statsGrid,
        reportButtons,
        new Separator(),
        sectionTitle("Export Reports"),
        muted("Download your parking records and revenue summaries as CSV files."),
        exportButtons
    );

    card.setPadding(new Insets(22));
    card.setStyle(cardStyle());

    contentArea.getChildren().add(card);
    VBox.setVgrow(card, Priority.ALWAYS);
  }


private void exportPaymentHistoryCsv() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle("Save Payment History");
    chooser.setInitialFileName("ParkEase_Payment_History.csv");
    chooser.getExtensionFilters().add(
        new FileChooser.ExtensionFilter("CSV Files", "*.csv")
    );

    File file = chooser.showSaveDialog(
        contentArea.getScene().getWindow()
    );

    if (file == null) return;

    String sql =
        "SELECT v.vehicle_number, v.vehicle_type, " +
        "p.duration_hours, p.amount, p.payment_status, p.payment_time " +
        "FROM payments p " +
        "JOIN vehicles v ON p.vehicle_id = v.vehicle_id " +
        "ORDER BY p.payment_time DESC";

    try (Connection con = Database.getConnection();
         PreparedStatement ps = con.prepareStatement(sql);
         ResultSet rs = ps.executeQuery();
         java.io.BufferedWriter writer = Files.newBufferedWriter(
             file.toPath(), StandardCharsets.UTF_8
         )) {

        writer.write("Vehicle Number,Vehicle Type,Billed Hours,Amount,Payment Status,Payment Time");
        writer.newLine();

        while (rs.next()) {
            writer.write(
                csvCell(rs.getString("vehicle_number")) + "," +
                csvCell(rs.getString("vehicle_type")) + "," +
                csvCell(rs.getString("duration_hours")) + "," +
                csvCell(rs.getString("amount")) + "," +
                csvCell(rs.getString("payment_status")) + "," +
                csvCell(String.valueOf(rs.getTimestamp("payment_time")))
            );
            writer.newLine();
        }

        showAlert(
            Alert.AlertType.INFORMATION,
            "Export successful",
            "Payment history saved to:\n" + file.getAbsolutePath()
        );

    } catch (SQLException | IOException e) {
        showAlert(
            Alert.AlertType.ERROR,
            "Export failed",
            e.getMessage()
        );
    }
}


private void exportMonthlyRevenueCsv() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle("Save Monthly Revenue Report");
    chooser.setInitialFileName("ParkEase_Monthly_Revenue.csv");
    chooser.getExtensionFilters().add(
        new FileChooser.ExtensionFilter("CSV Files", "*.csv")
    );

    File file = chooser.showSaveDialog(
        contentArea.getScene().getWindow()
    );

    if (file == null) return;

    String sql =
        "SELECT DATE_FORMAT(payment_time, '%Y-%m') AS report_month, " +
        "COUNT(*) AS payment_count, " +
        "COALESCE(SUM(duration_hours), 0) AS total_hours, " +
        "COALESCE(SUM(amount), 0) AS revenue " +
        "FROM payments " +
        "GROUP BY YEAR(payment_time), MONTH(payment_time) " +
        "ORDER BY YEAR(payment_time), MONTH(payment_time)";

    try (Connection con = Database.getConnection();
         PreparedStatement ps = con.prepareStatement(sql);
         ResultSet rs = ps.executeQuery();
         java.io.BufferedWriter writer = Files.newBufferedWriter(
             file.toPath(), StandardCharsets.UTF_8
         )) {

        writer.write("Month,Completed Payments,Total Parking Hours,Revenue");
        writer.newLine();

        while (rs.next()) {
            writer.write(
                csvCell(rs.getString("report_month")) + "," +
                csvCell(rs.getString("payment_count")) + "," +
                csvCell(rs.getString("total_hours")) + "," +
                csvCell(rs.getString("revenue"))
            );
            writer.newLine();
        }

        showAlert(
            Alert.AlertType.INFORMATION,
            "Export successful",
            "Monthly revenue report saved to:\n" + file.getAbsolutePath()
        );

    } catch (SQLException | IOException e) {
        showAlert(
            Alert.AlertType.ERROR,
            "Export failed",
            e.getMessage()
        );
    }
}


private String csvCell(String value) {
    if (value == null) {
        return "\"\"";
    }

    return "\"" + value.replace("\"", "\"\"") + "\"";
}


    private void showDailyReport() {
        setPage("Daily Revenue Report");

        Label title = sectionTitle("Today's Revenue Report");
        Label desc = muted(
          "Daily parking revenue and completed payment summary."
        );

        double revenue = 0;
        int paymentsCount = 0;
        long parkingHours = 0;

        String sql =
            "SELECT COUNT(*), " +
            "COALESCE(SUM(amount), 0), " +
            "COALESCE(SUM(duration_hours), 0) " +
            "FROM payments " +
            "WHERE payment_time >= CURDATE() " +
            "AND payment_time < CURDATE() + INTERVAL 1 DAY";

        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

           if (rs.next()) {
               paymentsCount = rs.getInt(1);
               revenue = rs.getDouble(2);
               parkingHours = rs.getLong(3);
            }

        } catch (SQLException e) {
            showAlert(
                Alert.AlertType.ERROR,
                "Daily report error",
                e.getMessage()
            );
            return;
        }

        Label revenueValue = new Label(
            String.format("₹%.2f", revenue)
        );

        Label paymentValue = new Label(
            String.valueOf(paymentsCount)
        );

        Label hoursValue = new Label(
            String.valueOf(parkingHours)
        );

        Label[] values = {
            revenueValue, paymentValue, hoursValue
        };

        String[] headings = {
            "Today's Revenue",
            "Completed Payments",
            "Total Parking Hours"
        };

        GridPane grid = new GridPane();
        grid.setHgap(15);
        grid.setVgap(15);

        for (int i = 0; i < 3; i++) {
            Label heading = new Label(headings[i]);
            heading.setStyle(
                "-fx-text-fill: #738198;" +
                " -fx-font-size: 12px;"
            );

            values[i].setStyle(
                "-fx-font-size: 23px;" +
                " -fx-font-weight: bold;" +
                " -fx-text-fill: #172B4D;"
            );

            VBox statCard = new VBox(
              12, heading, values[i]
            );

            statCard.setPadding(new Insets(22));
            statCard.setMinWidth(200);
            statCard.setStyle(
                "-fx-background-color: #F4F7FC;" +
                " -fx-background-radius: 12;" +
                " -fx-border-color: #E2E8F0;" +
                " -fx-border-radius: 12;"
            );

            grid.add(statCard, i, 0);
        }

        Button backButton = new Button("Back to Reports");

        backButton.setStyle(
            "-fx-background-color: #172B4D;" +
            " -fx-text-fill: white;" +
            " -fx-font-weight: bold;" +
            " -fx-padding: 10 18;" +
            " -fx-background-radius: 8;"
        );

        backButton.setOnAction(e -> showReports());

        VBox card = new VBox(
          18, title, desc, grid, backButton
        );

        card.setPadding(new Insets(22));
        card.setStyle(cardStyle());

        contentArea.getChildren().add(card);
        VBox.setVgrow(card, Priority.ALWAYS);
    }



private void showMonthlyReport() {

    setPage("Monthly Revenue Report");

    Label title = sectionTitle("Monthly Revenue Report");

    Label desc = muted(
        "Current month summary and revenue performance over the last six months."
    );

    double revenue = 0;
    long paymentCount = 0;
    long parkingHours = 0;

    // 1. Current month statistics
    String sql =
        "SELECT COUNT(*), " +
        "COALESCE(SUM(amount), 0), " +
        "COALESCE(SUM(duration_hours), 0) " +
        "FROM payments " +
        "WHERE payment_time >= DATE_FORMAT(CURDATE(), '%Y-%m-01') " +
        "AND payment_time < DATE_FORMAT(CURDATE() + INTERVAL 1 MONTH, '%Y-%m-01')";

    try (Connection con = Database.getConnection();
         PreparedStatement ps = con.prepareStatement(sql);
         ResultSet rs = ps.executeQuery()) {

        if (rs.next()) {
            paymentCount = rs.getLong(1);
            revenue = rs.getDouble(2);
            parkingHours = rs.getLong(3);
        }

    } catch (SQLException e) {
        showAlert(
            Alert.AlertType.ERROR,
            "Monthly report error",
            e.getMessage()
        );
        return;
    }

    // 2. Create summary cards
    String[] headings = {
        "Monthly Revenue",
        "Completed Payments",
        "Total Parking Hours"
    };

    Label[] values = {
        new Label(String.format("₹%.2f", revenue)),
        new Label(String.valueOf(paymentCount)),
        new Label(String.valueOf(parkingHours))
    };

    GridPane grid = new GridPane();
    grid.setHgap(15);
    grid.setVgap(15);

    for (int i = 0; i < 3; i++) {

        Label heading = new Label(headings[i]);

        heading.setStyle(
            "-fx-text-fill: #738198;" +
            " -fx-font-size: 12px;"
        );

        values[i].setStyle(
            "-fx-font-size: 23px;" +
            " -fx-font-weight: bold;" +
            " -fx-text-fill: #172B4D;"
        );

        VBox statCard = new VBox(
            12, heading, values[i]
        );

        statCard.setPadding(new Insets(22));
        statCard.setMinWidth(200);

        statCard.setStyle(
            "-fx-background-color: #F4F7FC;" +
            " -fx-background-radius: 12;" +
            " -fx-border-color: #E2E8F0;" +
            " -fx-border-radius: 12;"
        );

        grid.add(statCard, i, 0);
    }

    // 3. Create chart
    Label chartTitle = sectionTitle(
        "Last 6 Months Revenue"
    );

    CategoryAxis xAxis = new CategoryAxis();
    xAxis.setLabel("Month");

    NumberAxis yAxis = new NumberAxis();
    yAxis.setLabel("Revenue (₹)");
    yAxis.setForceZeroInRange(true);

    BarChart<String, Number> chart =
        new BarChart<>(xAxis, yAxis);

    chart.setTitle("Monthly Revenue Comparison");
    chart.setLegendVisible(false);
    chart.setAnimated(false);
    chart.setCategoryGap(35);
    chart.setPrefHeight(400);
    chart.setMinHeight(350);

    XYChart.Series<String, Number> series =
        new XYChart.Series<>();

    series.setName("Revenue");

    // 4. Retrieve monthly revenue from MySQL
    String chartSql =
        "SELECT DATE_FORMAT(payment_time, '%b %Y') AS month_name, " +
        "SUM(amount) AS monthly_revenue " +
        "FROM payments " +
        "WHERE payment_time >= DATE_FORMAT(CURDATE() - INTERVAL 5 MONTH, '%Y-%m-01') " +
        "AND payment_time < DATE_FORMAT(CURDATE() + INTERVAL 1 MONTH, '%Y-%m-01') " +
        "GROUP BY YEAR(payment_time), MONTH(payment_time), " +
        "DATE_FORMAT(payment_time, '%b %Y') " +
        "ORDER BY YEAR(payment_time), MONTH(payment_time)";

    java.util.Map<String, Double> monthlyData =
        new java.util.HashMap<>();

    try (Connection con = Database.getConnection();
         PreparedStatement ps = con.prepareStatement(chartSql);
         ResultSet rs = ps.executeQuery()) {

        while (rs.next()) {
            monthlyData.put(
                rs.getString("month_name"),
                rs.getDouble("monthly_revenue")
            );
        }

    } catch (SQLException e) {
        showAlert(
            Alert.AlertType.ERROR,
            "Chart error",
            e.getMessage()
        );
        return;
    }

    // 5. Add all six months, including zero-revenue months
    for (int i = 5; i >= 0; i--) {

        java.time.YearMonth month =
            java.time.YearMonth.now().minusMonths(i);

        String monthName = month.format(
            java.time.format.DateTimeFormatter.ofPattern(
                "MMM yyyy",
                java.util.Locale.ENGLISH
            )
        );

        double amount = monthlyData.getOrDefault(
            monthName, 0.0
        );

        series.getData().add(
            new XYChart.Data<>(monthName, amount)
        );
    }

    chart.getData().add(series);

    // 6. Back button
    Button backButton = new Button(
        "Back to Reports"
    );

    backButton.setOnAction(e -> showReports());

    backButton.setStyle(
        "-fx-background-color: #172B4D;" +
        " -fx-text-fill: white;" +
        " -fx-font-weight: bold;" +
        " -fx-padding: 10 18;" +
        " -fx-background-radius: 8;"
    );

    // 7. Create report layout
    VBox card = new VBox(
        18,
        title,
        desc,
        grid,
        chartTitle,
        chart,
        backButton
    );

    card.setPadding(new Insets(22));
    card.setStyle(cardStyle());

    ScrollPane scroll = new ScrollPane(card);
    scroll.setFitToWidth(true);

    scroll.setStyle(
        "-fx-background: transparent;" +
        " -fx-background-color: transparent;"
    );

    contentArea.getChildren().add(scroll);
    VBox.setVgrow(scroll, Priority.ALWAYS);
}

    private void registerVehicle() {
        String number = vehicleNumber.getText().trim().toUpperCase();
        String type = vehicleType.getValue();
        if (number.isEmpty() || type == null) {
            showAlert(Alert.AlertType.WARNING, "Missing information", "Enter the vehicle number and select its type.");
            return;
        }
        if (!number.matches("[A-Z0-9 -]{4,20}")) {
            showAlert(Alert.AlertType.WARNING, "Invalid vehicle number", "Use 4–20 letters, numbers, spaces or hyphens.");
            return;
        }

        try (Connection con = Database.getConnection()) {
            con.setAutoCommit(false);
            try {
                String checkSql = "SELECT COUNT(*) FROM vehicles WHERE vehicle_number=? AND exit_time IS NULL";
                try (PreparedStatement ps = con.prepareStatement(checkSql)) {
                    ps.setString(1, number);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        if (rs.getInt(1) > 0) throw new Exception("This vehicle is already parked.");
                    }
                }

                int slotId;
                String slotNumber;
                String slotSql = "SELECT slot_id, slot_number FROM parking_slots " +
                        "WHERE vehicle_type=? AND status='AVAILABLE' ORDER BY slot_number LIMIT 1 FOR UPDATE";
                try (PreparedStatement ps = con.prepareStatement(slotSql)) {
                    ps.setString(1, type);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new Exception("No available slot for this vehicle type.");
                        slotId = rs.getInt("slot_id");
                        slotNumber = rs.getString("slot_number");
                    }
                }

                String insertSql = "INSERT INTO vehicles (vehicle_number, vehicle_type, slot_id, entry_time) VALUES (?, ?, ?, ?)";
                try (PreparedStatement ps = con.prepareStatement(insertSql)) {
                    ps.setString(1, number);
                    ps.setString(2, type);
                    ps.setInt(3, slotId);
                    ps.setTimestamp(4, Timestamp.valueOf(LocalDateTime.now()));
                    ps.executeUpdate();
                }

                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE parking_slots SET status='OCCUPIED' WHERE slot_id=?")) {
                    ps.setInt(1, slotId);
                    ps.executeUpdate();
                }
                con.commit();
                vehicleNumber.clear();
                vehicleType.setValue(null);
                showAlert(Alert.AlertType.INFORMATION, "Vehicle registered",
                        "Vehicle " + number + " has been assigned slot " + slotNumber + ".");
            } catch (Exception e) {
                con.rollback();
                showAlert(Alert.AlertType.ERROR, "Entry failed", e.getMessage());
            } finally {
                con.setAutoCommit(true);
            }
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Database error", e.getMessage());
        }
        refreshData();
        if ("Parking Slots".equals(pageTitle.getText())) showSlots();
    }

    private void exitVehicle() {
        VehicleRow selected = vehicleTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(Alert.AlertType.WARNING, "Select a vehicle", "Select a parked vehicle from the table first.");
            return;
        }

        try (Connection con = Database.getConnection()) {
            con.setAutoCommit(false);
            try {
                LocalDateTime exitTime = LocalDateTime.now();
                long minutes = Math.max(0, Duration.between(selected.entryTime, exitTime).toMinutes());
                long billedHours = Math.max(1, (minutes + 59) / 60);
                int rate = rates.get(selected.vehicleType);
                double amount = billedHours * rate;

                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE vehicles SET exit_time=? WHERE vehicle_id=? AND exit_time IS NULL")) {
                    ps.setTimestamp(1, Timestamp.valueOf(exitTime));
                    ps.setInt(2, selected.vehicleId);
                    if (ps.executeUpdate() != 1) throw new Exception("Vehicle exit could not be processed.");
                }
                try (PreparedStatement ps = con.prepareStatement(
                        "INSERT INTO payments (vehicle_id, duration_hours, amount, payment_status) VALUES (?, ?, ?, 'PAID')")) {
                    ps.setInt(1, selected.vehicleId);
                    ps.setLong(2, billedHours);
                    ps.setDouble(3, amount);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE parking_slots SET status='AVAILABLE' WHERE slot_id=?")) {
                    ps.setInt(1, selected.slotId);
                    ps.executeUpdate();
                }
                con.commit();
                showAlert(Alert.AlertType.INFORMATION, "Parking receipt",
                        "Vehicle: " + selected.vehicleNumber +
                        "\nParking slot: " + selected.slotNumber +
                        "\nDuration: " + minutes + " minutes" +
                        "\nBillable hours: " + billedHours +
                        "\nRate: ₹" + rate + " / hour" +
                        "\nTotal paid: ₹" + String.format("%.2f", amount));
            } catch (Exception e) {
                con.rollback();
                showAlert(Alert.AlertType.ERROR, "Exit failed", e.getMessage());
            } finally {
                con.setAutoCommit(true);
            }
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Database error", e.getMessage());
        }
        refreshData();
        if ("Parking Slots".equals(pageTitle.getText())) showSlots();
    }

    private void refreshData() {
        vehicleList.clear();
        try (Connection con = Database.getConnection()) {
            String sql = "SELECT v.vehicle_id, v.vehicle_number, v.vehicle_type, v.slot_id, " +
                    "s.slot_number, v.entry_time FROM vehicles v JOIN parking_slots s ON v.slot_id=s.slot_id " +
                    "WHERE v.exit_time IS NULL ORDER BY v.entry_time DESC";
            try (Statement st = con.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                while (rs.next()) {
                    vehicleList.add(new VehicleRow(rs.getInt("vehicle_id"), rs.getString("vehicle_number"),
                            rs.getString("vehicle_type"), rs.getInt("slot_id"), rs.getString("slot_number"),
                            rs.getTimestamp("entry_time").toLocalDateTime()));
                }
            }

            try (Statement st = con.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) total, COALESCE(SUM(status='OCCUPIED'),0) occupied FROM parking_slots")) {
                if (rs.next()) {
                    int total = rs.getInt("total");
                    int occupied = rs.getInt("occupied");
                    totalLabel.setText(String.valueOf(total));
                    occupiedLabel.setText(String.valueOf(occupied));
                    availableLabel.setText(String.valueOf(total - occupied));
                }
            }
            try (Statement st = con.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COALESCE(SUM(amount),0) FROM payments WHERE DATE(payment_time)=CURDATE()")) {
                if (rs.next()) revenueLabel.setText("₹" + String.format("%.2f", rs.getDouble(1)));
            }
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Refresh failed", e.getMessage());
        }
    }

    private String cardStyle() {
        return "-fx-background-color: white; -fx-background-radius: 14;" +
                "-fx-border-color: #E7EDF5; -fx-border-radius: 14;";
    }

    private Label sectionTitle(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: #172B4D;");
        return label;
    }

    private Label muted(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-size: 11px; -fx-text-fill: #8290A5;");
        return label;
    }

    private Label fieldLabel(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #52627A;");
        return label;
    }

    private void styleInput(Control control) {
        control.setStyle("-fx-background-color: #F8FAFD; -fx-border-color: #DDE5EF;" +
                "-fx-border-radius: 8; -fx-background-radius: 8; -fx-padding: 10;" +
                "-fx-font-size: 12px;");
        control.setMaxWidth(Double.MAX_VALUE);
    }

    private Button primaryButton(String text) {
        Button b = new Button(text);
        b.setStyle("-fx-background-color: #2864B4; -fx-text-fill: white; -fx-font-weight: bold;" +
                "-fx-padding: 12 16; -fx-background-radius: 8; -fx-cursor: hand;");
        return b;
    }

    private Button dangerButton(String text) {
        Button b = new Button(text);
        b.setStyle("-fx-background-color: #B93B43; -fx-text-fill: white; -fx-font-weight: bold;" +
                "-fx-padding: 10 14; -fx-background-radius: 8; -fx-cursor: hand;");
        return b;
    }

    private Button secondaryButton(String text) {
        Button b = new Button(text);
        b.setStyle("-fx-background-color: #EEF3F9; -fx-text-fill: #315174; -fx-font-weight: bold;" +
                "-fx-padding: 10 14; -fx-background-radius: 8; -fx-cursor: hand;");
        return b;
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    public static class VehicleRow {
        private final int vehicleId;
        private final String vehicleNumber;
        private final String vehicleType;
        private final int slotId;
        private final String slotNumber;
        private final LocalDateTime entryTime;

        public VehicleRow(int vehicleId, String vehicleNumber, String vehicleType,
                          int slotId, String slotNumber, LocalDateTime entryTime) {
            this.vehicleId = vehicleId;
            this.vehicleNumber = vehicleNumber;
            this.vehicleType = vehicleType;
            this.slotId = slotId;
            this.slotNumber = slotNumber;
            this.entryTime = entryTime;
        }
    }

    public static class PaymentRow {
        private final String vehicle, hours, amount, time;
        public PaymentRow(String vehicle, String hours, String amount, String time) {
            this.vehicle = vehicle;
            this.hours = hours;
            this.amount = amount;
            this.time = time;
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
    private void logout() {

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);

        confirm.setTitle("Logout Confirmation");
        confirm.setHeaderText("Are you sure you want to logout?");
        confirm.setContentText("You will return to the admin login screen.");

        confirm.showAndWait().ifPresent(response -> {

            if (response == ButtonType.OK) {

               // Clear administrator session
               loggedInAdminId = -1;
               loggedInUsername = "";

               // Clear sensitive form data
               vehicleNumber.clear();
               vehicleType.setValue(null);

               // Clear displayed vehicle selection
               vehicleTable.getSelectionModel().clearSelection();

               // Return to login screen
               showLogin();
            }
        });
    }

    private void startSlotAutoRefresh() {
        if (slotRefreshTimeline != null) {
            slotRefreshTimeline.stop();
        }

        slotRefreshTimeline = new Timeline(
            new KeyFrame(
                javafx.util.Duration.seconds(10),
                event -> {
                    if ("Parking Slots".equals(pageTitle.getText())) {
                        showSlots();
                    }
                }
            )
        );

        slotRefreshTimeline.setCycleCount(Timeline.INDEFINITE);
        slotRefreshTimeline.play();
    }

    private String hashPassword(String password) {
        return BCrypt.hashpw(
            password,
            BCrypt.gensalt(12)
        );
    }

    private boolean verifyPassword(
            String password,
            String hashedPassword) {

        return BCrypt.checkpw(password, hashedPassword);
    }
}
