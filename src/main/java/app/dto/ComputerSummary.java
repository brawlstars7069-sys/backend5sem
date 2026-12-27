package app.dto;

import app.domain.Computer;
import app.domain.ComputerStatus;
import app.domain.ComputerType;

public record ComputerSummary(
        Long id,
        String name,
        ComputerType type,
        double hourlyRate,
        ComputerStatus status,
        String ipAddress,
        String specs
) {
    public static ComputerSummary from(Computer pc) {
        if (pc == null) return null;
        return new ComputerSummary(
                pc.getId(),
                pc.getName(),
                pc.getType(),
                pc.getHourlyRate(),
                pc.getStatus(),
                pc.getIpAddress(),
                pc.getSpecs()
        );
    }
}
