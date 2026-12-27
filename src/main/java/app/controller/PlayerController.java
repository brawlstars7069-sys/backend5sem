package app.controller;

import app.domain.PlayerType;
import app.dto.PlayerDto;
import app.dto.PlayerResponse;
import app.security.ClubUserDetails;
import app.service.ClubService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/players", "/players"})
public class PlayerController {

    private final ClubService clubService;

    public PlayerController(ClubService clubService) {
        this.clubService = clubService;
    }

    @GetMapping
    public List<PlayerResponse> getPlayers(
            @RequestParam(required = false) PlayerType type,
            @RequestParam(required = false) Boolean hasActiveComputers,
            @RequestParam(required = false) Boolean hasActiveSession,
            @RequestParam(required = false) String search,
            @AuthenticationPrincipal ClubUserDetails principal
    ) {
        Boolean activeFilter = hasActiveComputers != null ? hasActiveComputers : hasActiveSession;
        return clubService.getPlayers(type, activeFilter, search, principal.toActor());
    }

    @GetMapping("/{id}")
    public PlayerResponse getPlayer(@PathVariable Long id,
                                    @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.getPlayer(id, principal.toActor());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PlayerResponse createPlayer(@Valid @RequestBody PlayerDto dto,
                                       @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.createPlayer(dto.nickname(), dto.phone(), dto.type(), dto.ownerId(), principal.toActor());
    }

    @PutMapping("/{id}")
    public PlayerResponse updatePlayer(@PathVariable Long id,
                                       @Valid @RequestBody PlayerDto dto,
                                       @AuthenticationPrincipal ClubUserDetails principal) {
        return clubService.updatePlayer(id, dto.nickname(), dto.phone(), dto.type(), dto.ownerId(), principal.toActor());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePlayer(@PathVariable Long id,
                             @AuthenticationPrincipal ClubUserDetails principal) {
        clubService.deletePlayer(id, principal.toActor());
    }
}
