
package projectcsi.reservoir;

public class Event {

    private int eventId;
    private int hostAccountId;
    private String hostName;
    private String eventName;
    private String description;
    private String location;
    private String date;
    private String time;
    private String endTime;
    private int capacity;
    private double price;
    private int ticketsReserved;

    // Original constructor for existing frontend functionality.
    public Event(
            String eventName,
            String description,
            String location,
            String date,
            String time,
            int capacity,
            double price) {

        this.eventName = eventName;
        this.description = description;
        this.location = location;
        this.date = date;
        this.time = time;
        this.capacity = capacity;
        this.price = price;
    }

    // New constructor for events retrieved from the database.
    public Event(
            int eventId,
            int hostAccountId,
            String hostName,
            String eventName,
            String description,
            String location,
            String date,
            String time,
            String endTime,
            int capacity,
            double price,
            int ticketsReserved) {

        this.eventId = eventId;
        this.hostAccountId = hostAccountId;
        this.hostName = hostName;
        this.eventName = eventName;
        this.description = description;
        this.location = location;
        this.date = date;
        this.time = time;
        this.endTime = endTime;
        this.capacity = capacity;
        this.price = price;
        this.ticketsReserved = ticketsReserved;
    }

    public int getEventId() {
        return eventId;
    }

    public int getHostAccountId() {
        return hostAccountId;
    }

    public String getHostName() {
        return hostName;
    }

    public String getEventName() {
        return eventName;
    }

    public String getDescription() {
        return description;
    }

    public String getLocation() {
        return location;
    }

    public String getDate() {
        return date;
    }

    public String getTime() {
        return time;
    }

    public String getEndTime() {
        return endTime;
    }

    public int getCapacity() {
        return capacity;
    }

    public double getPrice() {
        return price;
    }

    public int getTicketsReserved() {
        return ticketsReserved;
    }

    public int getRemainingCapacity() {
        return capacity - ticketsReserved;
    }

    public boolean isSoldOut() {
        return getRemainingCapacity() <= 0;
    }
}
