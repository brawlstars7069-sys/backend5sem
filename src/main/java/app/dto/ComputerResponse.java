package app.dto;

import app.domain.Actor;
import app.domain.Computer;
import app.domain.ComputerStatus;
import app.domain.ComputerType;
import app.domain.Player;

import java.util.Objects;

public record ComputerResponse(
        Long id,
        String name,
        ComputerType type,
        double hourlyRate,
        ComputerStatus status,
        Long occupiedByPlayerId,
        PlayerSummary occupiedByPlayer,
        String ipAddress,
        String specs
) {
    public static ComputerResponse from(Computer pc, Actor actor) {
        Player occupant = pc.getOccupiedBy();
        PlayerSummary summary = null;
        if (occupant != null) {
            boolean canSeePrivateData = actor != null
                    && (actor.isAdmin() || Objects.equals(occupant.getOwnerId(), actor.userId()));
            summary = canSeePrivateData ? PlayerSummary.from(occupant) : PlayerSummary.fromPublic(occupant);
        }
        return new ComputerResponse(
                pc.getId(),
                pc.getName(),
                pc.getType(),
                pc.getHourlyRate(),
                pc.getStatus(),
                pc.getOccupiedByPlayerId(),
                summary,
                pc.getIpAddress(),
                pc.getSpecs()
        );
    }
}
