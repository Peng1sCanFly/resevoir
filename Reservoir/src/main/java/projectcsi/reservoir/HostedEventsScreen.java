package projectcsi.reservoir;

import java.sql.SQLException;
import java.util.List;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class HostedEventsScreen {

    private final Stage stage;
    private final Account account;
    private final Runnable backToEvents;
    private final EventDAO eventDAO = new EventDAO();

    public HostedEventsScreen(Stage stage, Account account,
            Runnable backToEvents) {
        this.stage = stage;
        this.account = account;
        this.backToEvents = backToEvents;
    }

    public void show() {
        Label title = new Label("ALL HOSTED EVENTS");
        title.setStyle("-fx-font-size: 30px; -fx-font-weight: bold;");
        Label subtitle = new Label("Browse events hosted on Reservoir.");
        Label notice = new Label("Demo reservations only. No payment is collected.");
        notice.setWrapText(true);
        VBox list = new VBox(15);
        list.setAlignment(Pos.CENTER);
        Button back = new Button("Back to Events");
        back.setPrefSize(250, 40);
        back.setOnAction(action -> backToEvents.run());

        if (account == null) {
            list.getChildren().add(new Label("Please log in to browse events."));
        } else {
            try {
                List<Event> events = eventDAO.getAllEvents();
                List<Event> registered = eventDAO.getRegisteredEvents(account.getAccountId());
                if (events.isEmpty()) {
                    list.getChildren().add(new Label("No hosted events yet."));
                }
                for (Event event : events) {
                    boolean alreadyRegistered = registered.stream().anyMatch(
                            item -> item.getEventId() == event.getEventId());
                    list.getChildren().add(createCard(event, alreadyRegistered));
                }
            } catch (SQLException ex) {
                list.getChildren().add(new Label("Could not load events. Please try again."));
                ex.printStackTrace();
            }
        }
        VBox layout = new VBox(15, title, subtitle, notice, list, back);
        layout.setAlignment(Pos.CENTER);
        layout.setPadding(new Insets(30));
        ScrollPane scroll = new ScrollPane(layout);
        scroll.setFitToWidth(true);
        Scene scene = new Scene(scroll, 900, 650);
        App.applyStylesheet(scene);
        stage.setScene(scene);
    }

    private VBox createCard(Event event, boolean alreadyRegistered) {
        Label name = new Label(event.getEventName());
        name.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        Label description = new Label(event.getDescription() == null ? "" : event.getDescription());
        description.setWrapText(true);
        int remaining = Math.max(0, event.getRemainingCapacity());
        TextField quantity = new TextField("1");
        quantity.setMaxWidth(150);
        Label message = new Label();
        message.setWrapText(true);
        Button register = new Button("Register (Demo)");
        if (alreadyRegistered || remaining == 0) {
            register.setDisable(true);
            quantity.setDisable(true);
            register.setText(alreadyRegistered ? "Already Registered" : "Sold Out");
        }
        register.setOnAction(action -> {
            try {
                int tickets = Integer.parseInt(quantity.getText().trim());
                if (tickets <= 0 || tickets > remaining) {
                    message.setText("Enter a ticket quantity between 1 and " + remaining + ".");
                    return;
                }
                java.math.BigDecimal total = java.math.BigDecimal.valueOf(event.getPrice())
                        .setScale(2, java.math.RoundingMode.HALF_UP)
                        .multiply(java.math.BigDecimal.valueOf(tickets));
                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                confirm.setHeaderText("Register for " + event.getEventName() + "?");
                confirm.setContentText("Tickets: " + tickets + "\nListed total: $" + total
                        + "\nDemo only; no payment will be collected.");
                if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
                boolean saved = ReservationDAO.registerForHostedEvent(
                        account.getAccountId(), event.getEventId(), tickets);
                if (!saved) {
                    message.setText("Registration could not be saved. Availability may have changed or you may already be registered.");
                    return;
                }
                Alert success = new Alert(Alert.AlertType.INFORMATION);
                success.setHeaderText("Reservation saved successfully!");
                success.setContentText("Open My Reservations to see your demo reservation.");
                success.showAndWait();
                show();
            } catch (NumberFormatException ex) {
                message.setText("Enter a valid whole number of tickets.");
            } catch (SQLException | IllegalArgumentException ex) {
                message.setText("Could not save reservation. Please try again.");
                ex.printStackTrace();
            }
        });
        VBox card = new VBox(6, name, description,
                new Label("Host: " + event.getHostName()),
                new Label("Location: " + event.getLocation()),
                new Label("Date: " + event.getDate()),
                new Label("Time: " + event.getTime()),
                new Label("Capacity: " + event.getCapacity()),
                new Label("Tickets reserved: " + event.getTicketsReserved()),
                new Label("Remaining capacity: " + remaining),
                new Label(String.format("Price per ticket: $%.2f", event.getPrice())),
                new Label("Number of tickets"), quantity, register, message);
        card.setMaxWidth(550);
        card.setPadding(new Insets(15));
        card.setStyle("-fx-border-color: lightgray; -fx-border-radius: 8px; -fx-background-radius: 8px;");
        return card;
    }
}

