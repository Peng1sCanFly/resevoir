package projectcsi.reservoir;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class CreateEventScreen {

        private final Stage stage;
        private final ArrayList<Event> events;
        private final Runnable backToDashboard;

        private Account currentAccount;

        private final EventDAO eventDAO = new EventDAO();

        public CreateEventScreen(
                        Stage stage,
                        ArrayList<Event> events,
                        Runnable backToDashboard) {

                this.stage = stage;
                this.events = events;
                this.backToDashboard = backToDashboard;
        }

        // Receive the currently logged-in account.
        public void setAccount(Account account) {
                this.currentAccount = account;
        }

        // Check that the logged-in account has a saved payment card in SQLite.
        private boolean canHostEvent() {

                if (currentAccount == null || currentAccount.getAccountId() <= 0) {
                        showHostWarning("Please log in before creating an event.");
                        return false;
                }

                String sql = "SELECT 1 FROM payment_methods "
                                + "WHERE account_id = ? "
                                + "AND card_number IS NOT NULL "
                                + "AND TRIM(card_number) <> '' "
                                + "LIMIT 1";

                try (Connection connection = DatabaseConnection.getConnection();
                                PreparedStatement statement = connection.prepareStatement(sql)) {

                        statement.setInt(1, currentAccount.getAccountId());

                        try (ResultSet result = statement.executeQuery()) {
                                if (result.next()) {
                                        return true;
                                }
                        }

                        showHostWarning(
                                        "You must add a saved payment method in Account "
                                                        + "before creating an event.");
                        return false;

                } catch (SQLException ex) {
                        ex.printStackTrace();

                        showHostWarning(
                                        "Unable to verify your payment method. "
                                                        + "Event creation has been blocked.");
                        return false;
                }
        }

        private void showHostWarning(String message) {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("Reservoir");
                alert.setHeaderText("Event Hosting Requirement");
                alert.setContentText(message);
                alert.showAndWait();
        }

        public void show() {

                // Check account and saved payment method before displaying the form.
                if (!canHostEvent()) {
                        backToDashboard.run();
                        return;
                }

                Label titleLabel = new Label("CREATE EVENT");
                titleLabel.getStyleClass().add("page-title");

                Label subtitleLabel = new Label(
                                "Enter the information for your event.");

                // EVENT NAME
                Label eventNameLabel = new Label("Event Name");

                TextField eventNameField = new TextField();
                eventNameField.setPromptText("Enter event name");
                eventNameField.setMaxWidth(350);
                eventNameField.getStyleClass().add("form-field");

                // DESCRIPTION
                Label descriptionLabel = new Label("Description");

                TextArea descriptionArea = new TextArea();
                descriptionArea.setPromptText("Enter event description");
                descriptionArea.setMaxWidth(350);
                descriptionArea.setPrefHeight(80);
                descriptionArea.setWrapText(true);
                descriptionArea.getStyleClass().add("form-field");

                // LOCATION
                Label locationLabel = new Label("Location");

                TextField locationField = new TextField();
                locationField.setPromptText("Enter or search for an address");
                locationField.setMaxWidth(350);
                locationField.getStyleClass().add("form-field");

                // Enable Photon address autocomplete.
                PhotonAddressAutocomplete autocomplete = new PhotonAddressAutocomplete(locationField);

                // MAP LOCATION BUTTON
                Button selectLocationButton = new Button("Select Location");
                selectLocationButton.setPrefSize(150, 35);
                selectLocationButton.getStyleClass().add("action-button");

                selectLocationButton.setOnAction(action -> {
                        LocationPicker locationPicker = new LocationPicker(
                                        stage,
                                        selectedAddress -> locationField.setText(selectedAddress));

                        locationPicker.show();
                });

                HBox locationRow = new HBox(
                                10,
                                locationField,
                                selectLocationButton);
                locationRow.setAlignment(Pos.CENTER);

                // DATE
                Label dateLabel = new Label("Date");

                DatePicker datePicker = new DatePicker();
                datePicker.setPromptText("Choose a date");
                datePicker.setPrefWidth(350);

                // TIME
                Label timeLabel = new Label("Time");

                TextField timeField = new TextField();
                timeField.setPromptText("Example: 7:00 PM");
                timeField.setMaxWidth(350);
                timeField.getStyleClass().add("form-field");

                // CAPACITY
                Label capacityLabel = new Label("How Many People");

                TextField capacityField = new TextField();
                capacityField.setPromptText("Enter number of people");
                capacityField.setMaxWidth(350);
                capacityField.getStyleClass().add("form-field");

                // COST
                Label priceLabel = new Label("Cost");

                TextField priceField = new TextField();
                priceField.setPromptText("Example: 25.00");
                priceField.setMaxWidth(350);
                priceField.getStyleClass().add("form-field");

                // MESSAGE
                Label messageLabel = new Label();
                messageLabel.setWrapText(true);
                messageLabel.getStyleClass().add("status-message");

                // CREATE BUTTON
                Button createButton = new Button("Create Event");
                createButton.setPrefSize(250, 40);
                createButton.getStyleClass().add("action-button");

                // BACK BUTTON
                Button backButton = new Button("Back to Dashboard");
                backButton.setPrefSize(250, 40);
                backButton.getStyleClass().add("navigation-button");

                // CREATE EVENT
                createButton.setOnAction(action -> {

                        // Confirm that the account is still available.
                        if (currentAccount == null) {
                                messageLabel.setText(
                                                "Please log in before creating an event.");
                                return;
                        }

                        // Recheck the saved payment method before creating the event.
                        if (!canHostEvent()) {
                                return;
                        }

                        String eventName = eventNameField.getText().trim();
                        String description = descriptionArea.getText().trim();
                        String location = locationField.getText().trim();
                        String time = timeField.getText().trim();
                        String capacityText = capacityField.getText().trim();
                        String priceText = priceField.getText().trim();

                        if (eventName.isEmpty()
                                        || description.isEmpty()
                                        || location.isEmpty()
                                        || datePicker.getValue() == null
                                        || time.isEmpty()
                                        || capacityText.isEmpty()
                                        || priceText.isEmpty()) {

                                messageLabel.setText("Please complete all fields.");
                                return;
                        }

                        try {
                                int capacity = Integer.parseInt(capacityText);
                                double price = Double.parseDouble(priceText);

                                if (capacity <= 0) {
                                        messageLabel.setText(
                                                        "Number of people must be greater than 0.");
                                        return;
                                }

                                if (!Double.isFinite(price) || price < 0) {
                                        messageLabel.setText(
                                                        "Please enter a valid non-negative cost.");
                                        return;
                                }

                                String date = datePicker.getValue().toString();

                                // Preserve the selected Photon suggestion and its coordinates.
                                // The Event constructor currently stores the address string.
                                PhotonAddressAutocomplete.AddressSuggestion selectedSuggestion = autocomplete
                                                .getSelectedSuggestion();

                                if (selectedSuggestion != null) {
                                        double latitude = selectedSuggestion.latitude();
                                        double longitude = selectedSuggestion.longitude();

                                        System.out.println("Selected latitude: " + latitude);
                                        System.out.println("Selected longitude: " + longitude);
                                }

                                // Use the existing seven-argument Event constructor.
                                Event newEvent = new Event(
                                                eventName,
                                                description,
                                                location,
                                                date,
                                                time,
                                                capacity,
                                                price);

                                // Save the event permanently to SQLite.
                                boolean created = eventDAO.createEvent(
                                                currentAccount.getAccountId(),
                                                newEvent);

                                if (!created) {
                                        messageLabel.setText("Unable to create event.");
                                        return;
                                }

                                // Refresh the existing application event list.
                                try {
                                        ArrayList<Event> refreshedEvents = new ArrayList<>(eventDAO.getAllEvents());

                                        events.clear();
                                        events.addAll(refreshedEvents);

                                        messageLabel.setText(
                                                        "Event created and saved successfully!");

                                } catch (SQLException refreshError) {
                                        messageLabel.setText(
                                                        "Event saved, but the event list "
                                                                        + "could not be refreshed.");

                                        refreshError.printStackTrace();
                                }

                                // Clear all fields after successful database saving.
                                eventNameField.clear();
                                descriptionArea.clear();
                                locationField.clear();
                                datePicker.setValue(null);
                                timeField.clear();
                                capacityField.clear();
                                priceField.clear();

                        } catch (NumberFormatException e) {
                                messageLabel.setText(
                                                "Number of people and cost must be numbers.");

                        } catch (IllegalArgumentException e) {
                                messageLabel.setText(
                                                "Please enter valid event information.");

                        } catch (SQLException e) {
                                messageLabel.setText(
                                                "Database error. Unable to save event.");

                                e.printStackTrace();
                        }
                });

                // RETURN TO DASHBOARD
                backButton.setOnAction(action -> backToDashboard.run());

                // PAGE LAYOUT
                VBox layout = new VBox(
                                8,
                                titleLabel,
                                subtitleLabel,
                                eventNameLabel,
                                eventNameField,
                                descriptionLabel,
                                descriptionArea,
                                locationLabel,
                                locationRow,
                                dateLabel,
                                datePicker,
                                timeLabel,
                                timeField,
                                capacityLabel,
                                capacityField,
                                priceLabel,
                                priceField,
                                createButton,
                                messageLabel,
                                backButton);

                layout.setAlignment(Pos.CENTER);
                layout.setPadding(new Insets(25));
                layout.getStyleClass().add("create-event-layout");

                Scene scene = new Scene(layout, 900, 700);

                App.applyStylesheet(scene);
                stage.setScene(scene);
        }
}
