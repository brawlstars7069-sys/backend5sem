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
        Double hourlyRate
) {}
