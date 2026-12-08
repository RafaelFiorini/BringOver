package app.bringover.domain.settings;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalTime;

@Entity
@Table(name = "platform_settings")
public class PlatformSettings {

    public static final Long SINGLETON_ID = 1L;

    @Id
    private Long id = SINGLETON_ID;

    @Column(name = "routing_window_start", nullable = false, length = 10)
    private String routingWindowStart = "07:00";

    @Column(name = "routing_window_end", nullable = false, length = 10)
    private String routingWindowEnd = "20:00";

    @Column(name = "routing_timezone", nullable = false, length = 50)
    private String routingTimezone = "America/Sao_Paulo";

    @Column(name = "allow_after_hours_if_online", nullable = false)
    private boolean allowAfterHoursIfOnline = true;

    @Column(name = "default_sla_minutes", nullable = false)
    private int defaultSlaMinutes = 60;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getRoutingWindowStart() { return routingWindowStart; }
    public void setRoutingWindowStart(String routingWindowStart) { this.routingWindowStart = routingWindowStart; }
    public String getRoutingWindowEnd() { return routingWindowEnd; }
    public void setRoutingWindowEnd(String routingWindowEnd) { this.routingWindowEnd = routingWindowEnd; }
    public LocalTime getRoutingWindowStartTime() { return LocalTime.parse(routingWindowStart); }
    public LocalTime getRoutingWindowEndTime() { return LocalTime.parse(routingWindowEnd); }
    public String getRoutingTimezone() { return routingTimezone; }
    public void setRoutingTimezone(String routingTimezone) { this.routingTimezone = routingTimezone; }
    public boolean isAllowAfterHoursIfOnline() { return allowAfterHoursIfOnline; }
    public void setAllowAfterHoursIfOnline(boolean allowAfterHoursIfOnline) { this.allowAfterHoursIfOnline = allowAfterHoursIfOnline; }
    public int getDefaultSlaMinutes() { return defaultSlaMinutes; }
    public void setDefaultSlaMinutes(int defaultSlaMinutes) { this.defaultSlaMinutes = defaultSlaMinutes; }
    public Instant getUpdatedAt() { return updatedAt; }
}
