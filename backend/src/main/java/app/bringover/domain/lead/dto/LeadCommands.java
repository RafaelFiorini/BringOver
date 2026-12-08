package app.bringover.domain.lead.dto;

import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.lead.duplicate.DuplicateResolution;
import app.bringover.domain.lead.timeline.InteractionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Small command payloads for lead actions. */
public final class LeadCommands {

    private LeadCommands() {
    }

    public record ChangeStatus(
            @NotNull(message = "Status is required") LeadStatus status,
            @Size(max = 500) String reason
    ) {
    }

    public record Reassign(
            @NotNull(message = "brokerId is required") Long brokerId,
            @Size(max = 500) String reason
    ) {
    }

    public record LogInteraction(
            @NotNull(message = "Interaction type is required") InteractionType type,
            @NotBlank(message = "Description is required") @Size(max = 2000) String description
    ) {
    }

    public record ResolveDuplicate(
            @NotNull(message = "Resolution is required") DuplicateResolution resolution,
            @Size(max = 255) String note
    ) {
    }
}
