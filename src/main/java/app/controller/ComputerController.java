package app.controller;

import app.domain.ComputerStatus;
import app.domain.ComputerType;
import app.dto.ComputerDto;
import app.dto.ComputerResponse;
import app.dto.OccupyDto;
import app.dto.TransferDto;
import app.security.ClubUserDetails;
import app.service.ClubService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/computers", "/computers"})
public class ComputerController {

    private final ClubService clubService;

    public ComputerController(ClubService clubService) {
        this.clubService = clubService;
    }

    @GetMapping
    public List<ComputerResponse> getComputers(
            @RequestParam(required = false) ComputerType type,
            @RequestParam(required = false) ComputerStatus status,
            @RequestParam(required = false) Double maxRate,
            @AuthenticationPrincipal ClubUserDetails principal
    ) {
        return clubService.getComputers(type, status, maxRate, principal.toActor());
    }

    @GetMapping("/{id}")
    public ComputerResponse getComputer(@PathVariable Long id,
                                        @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.getComputer(id, principal.toActor());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ComputerResponse createComputer(@Valid @RequestBody ComputerDto dto,
                                           @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.createComputer(
                dto.name(), dto.type(), dto.hourlyRate(), dto.ipAddress(), dto.specs(), principal.toActor()
        );
    }

    @PutMapping("/{id}")
    public ComputerResponse updateComputer(@PathVariable Long id,
                                           @Valid @RequestBody ComputerDto dto,
                                           @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.updateComputer(
                id, dto.name(), dto.type(), dto.hourlyRate(), dto.ipAddress(), dto.specs(), principal.toActor()
        );
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComputer(@PathVariable Long id,
                               @AuthenticationPrincipal ClubUserDetails principal) {
        clubService.deleteComputer(id, principal.toActor());
    }

    @PostMapping("/{id}/occupy")
    public ComputerResponse occupyComputer(@PathVariable Long id,
                                           @Valid @RequestBody OccupyDto dto,
                                           @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.occupyComputer(id, dto.playerId(), principal.toActor());
    }

    @PostMapping("/{id}/transfer")
    public ComputerResponse transferComputer(@PathVariable Long id,
                                             @Valid @RequestBody TransferDto dto,
                                             @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.transferComputer(id, dto.targetComputerId(), dto.playerId(), principal.toActor());
    }

    @PostMapping("/{id}/release")
    public ComputerResponse releaseComputer(@PathVariable Long id,
                                            @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.releaseComputer(id, principal.toActor());
    }

    @PostMapping("/{id}/maintenance")
    public ComputerResponse sendToMaintenance(@PathVariable Long id,
                                              @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.sendToMaintenance(id, principal.toActor());
    }

    @PostMapping("/{id}/complete-maintenance")
    public ComputerResponse completeMaintenance(@PathVariable Long id,
                                                @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.completeMaintenance(id, principal.toActor());
    }
}
