package app.dto;

import app.domain.Player;
import app.domain.PlayerType;

import java.util.Collections;
import java.util.List;
import java.util.Set;

public record PlayerResponse(
        Long id,
        String nickname,
        String phone,
        PlayerType type,
        Long ownerId,
        String ownerUsername,
        Set<Long> occupiedComputerIds,
        List<ComputerSummary> occupiedComputers,
        int maxComputers,
        double discountPercent,
        double balance
) {
    public static PlayerResponse from(Player player) {
        List<ComputerSummary> comps = player.getOccupiedComputers() != null
                ? player.getOccupiedComputers().stream().map(ComputerSummary::from).toList()
                : Collections.emptyList();

        return new PlayerResponse(
                player.getId(),
                player.getNickname(),
                player.getPhone(),
                player.getType(),
                player.getOwnerId(),
                player.getOwnerUsername(),
                Set.copyOf(player.getOccupiedComputerIds()),
                comps,
                player.getMaxComputers(),
                player.getDiscountPercent(),
                player.getBalance()
        );
    }
}
