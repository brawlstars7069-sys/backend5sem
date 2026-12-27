package app.dto;

import app.domain.ComputerType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ComputerDto(
        @NotBlank(message = "Имя компьютера обязательно")
        @Size(max = 100, message = "Имя компьютера не должно превышать 100 символов")
        String name,

        @NotNull(message = "Тип компьютера обязателен (STANDARD, VIP)")
        ComputerType type,

        @NotNull(message = "Почасовой тариф обязателен")
        @Positive(message = "Почасовой тариф должен быть > 0")
        Double hourlyRate,

        @Size(max = 45, message = "IP-адрес не должен превышать 45 символов")
        String ipAddress,

        @Size(max = 255, message = "Характеристики не должны превышать 255 символов")
        String specs
) {
    public ComputerDto(String name, ComputerType type, Double hourlyRate) {
        this(name, type, hourlyRate, null, null);
    }
}
