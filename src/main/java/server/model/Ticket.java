package server.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Ticket de estacionamento. Guarda uma "foto" da vaga: renomear a vaga depois não altera o ticket arquivado. */
public class Ticket {
    private final String ticketId;
    private final String licensePlate;
    private final String spotName;
    private final int floor;
    private final String type;
    private final LocalDateTime entryTime;
    private LocalDateTime exitTime;     // null enquanto ativo
    private Integer durationMinutes;    // null enquanto ativo
    private BigDecimal amount;          // null enquanto ativo
    private boolean active;

    public Ticket(String ticketId, String licensePlate, String spotName, int floor, String type,
                  LocalDateTime entryTime, LocalDateTime exitTime, Integer durationMinutes,
                  BigDecimal amount, boolean active) {
        this.ticketId = ticketId;
        this.licensePlate = licensePlate;
        this.spotName = spotName;
        this.floor = floor;
        this.type = type;
        this.entryTime = entryTime;
        this.exitTime = exitTime;
        this.durationMinutes = durationMinutes;
        this.amount = amount;
        this.active = active;
    }

    /** Fecha (arquiva) o ticket. */
    public void encerrar(LocalDateTime exitTime, int durationMinutes, BigDecimal amount) {
        this.exitTime = exitTime;
        this.durationMinutes = durationMinutes;
        this.amount = amount;
        this.active = false;
    }

    public String getTicketId() { return ticketId; }
    public String getLicensePlate() { return licensePlate; }
    public String getSpotName() { return spotName; }
    public int getFloor() { return floor; }
    public String getType() { return type; }
    public LocalDateTime getEntryTime() { return entryTime; }
    public LocalDateTime getExitTime() { return exitTime; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public BigDecimal getAmount() { return amount; }
    public boolean isActive() { return active; }
}
