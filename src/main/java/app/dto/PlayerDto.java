package app.dto;

import app.domain.PlayerType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PlayerDto(
        @NotBlank(message = "Никнейм игрока обязателен")
        @Size(max = 100, message = "Никнейм не должен превышать 100 символов")
        String nickname,

        @NotBlank(message = "Телефон игрока обязателен")
        @Size(max = 50, message = "Телефон не должен превышать 50 символов")
        String phone,

        @NotNull(message = "Тип игрока обязателен (REGULAR, VIP)")
        PlayerType type,

        Long ownerId
) {
    public PlayerDto(String nickname, String phone, PlayerType type) {
        this(nickname, phone, type, null);
    }
}
