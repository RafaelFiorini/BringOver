package app.bringover.domain.settings;

import app.bringover.common.exception.BusinessRuleException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlatformSettingsService {

    public record SettingsResponse(
            String routingWindowStart,
            String routingWindowEnd,
            String routingTimezone,
            boolean allowAfterHoursIfOnline,
            int defaultSlaMinutes,
            Instant updatedAt
    ) {
        static SettingsResponse from(PlatformSettings s) {
            return new SettingsResponse(
                    s.getRoutingWindowStart(),
                    s.getRoutingWindowEnd(),
                    s.getRoutingTimezone(),
                    s.isAllowAfterHoursIfOnline(),
                    s.getDefaultSlaMinutes(),
                    s.getUpdatedAt()
            );
        }
    }

    public record UpdateSettingsRequest(
            @NotNull String routingWindowStart,
            @NotNull String routingWindowEnd,
            @Size(min = 1, max = 50) String routingTimezone,
            @NotNull Boolean allowAfterHoursIfOnline,
            @NotNull @Min(1) @Max(1440) Integer defaultSlaMinutes
    ) {
    }

    private final PlatformSettingsRepository repository;

    public PlatformSettingsService(PlatformSettingsRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public PlatformSettings getEntity() {
        return repository.findById(PlatformSettings.SINGLETON_ID)
                .orElseGet(() -> repository.save(new PlatformSettings()));
    }

    @Transactional
    public SettingsResponse getSettings() {
        return SettingsResponse.from(getEntity());
    }

    @Transactional
    public SettingsResponse updateSettings(UpdateSettingsRequest req) {
        LocalTime parsedStart;
        LocalTime parsedEnd;
        try {
            parsedStart = LocalTime.parse(req.routingWindowStart().trim());
            parsedEnd = LocalTime.parse(req.routingWindowEnd().trim());
        } catch (Exception ex) {
            throw new BusinessRuleException("Formato de horário inválido. Use HH:mm (ex.: 07:00).");
        }
        if (!parsedEnd.isAfter(parsedStart)) {
            throw new BusinessRuleException("O horário de término deve ser maior que o horário de início.");
        }
        String tz = (req.routingTimezone() != null && !req.routingTimezone().isBlank())
                ? req.routingTimezone().trim()
                : "America/Sao_Paulo";
        try {
            ZoneId.of(tz);
        } catch (Exception ex) {
            throw new BusinessRuleException("Fuso horário inválido: " + tz);
        }

        PlatformSettings settings = getEntity();
        settings.setRoutingWindowStart(String.format("%02d:%02d", parsedStart.getHour(), parsedStart.getMinute()));
        settings.setRoutingWindowEnd(String.format("%02d:%02d", parsedEnd.getHour(), parsedEnd.getMinute()));
        settings.setRoutingTimezone(tz);
        settings.setAllowAfterHoursIfOnline(req.allowAfterHoursIfOnline());
        settings.setDefaultSlaMinutes(req.defaultSlaMinutes());

        return SettingsResponse.from(repository.save(settings));
    }

    public boolean isWithinRoutingWindow(PlatformSettings settings, Instant now) {
        ZoneId zone = ZoneId.of(settings.getRoutingTimezone());
        LocalTime localNow = now.atZone(zone).toLocalTime();
        return !localNow.isBefore(settings.getRoutingWindowStartTime())
                && !localNow.isAfter(settings.getRoutingWindowEndTime());
    }
}
