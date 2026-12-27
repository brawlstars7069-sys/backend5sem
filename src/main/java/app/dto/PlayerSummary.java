package app.dto;

import app.domain.Player;
import app.domain.PlayerType;

public record PlayerSummary(
        Long id,
        String nickname,
        String phone,
        PlayerType type
) {
    public static PlayerSummary from(Player p) {
        if (p == null) return null;
        return new PlayerSummary(
                p.getId(),
                p.getNickname(),
                p.getPhone(),
                p.getType()
        );
    }

    public static PlayerSummary fromPublic(Player p) {
        if (p == null) return null;
        return new PlayerSummary(
                p.getId(),
                p.getNickname(),
                null,
                p.getType()
        );
    }
}
