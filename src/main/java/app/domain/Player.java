package app.domain;

import jakarta.persistence.*;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Table(name = "players")
public class Player {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String nickname;

    @Column(name = "nickname_normalized", nullable = false, unique = true, length = 100)
    private String nicknameNormalized;

    @Column(nullable = false, unique = true, length = 50)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PlayerType type = PlayerType.REGULAR;

    @Column(nullable = false)
    private double balance = 0.0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private UserAccount owner;

    @OneToMany(mappedBy = "occupiedBy", fetch = FetchType.LAZY)
    private Set<Computer> occupiedComputers = new HashSet<>();

    public Player() {
    }

    public Player(Long id, String nickname, String phone, PlayerType type, UserAccount owner) {
        this.id = id;
        setNickname(nickname);
        this.phone = phone;
        this.type = type;
        this.balance = 0.0;
        this.owner = owner;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
        this.nicknameNormalized = normalize(nickname);
    }

    public String getNicknameNormalized() {
        return nicknameNormalized;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public PlayerType getType() {
        return type;
    }

    public void setType(PlayerType type) {
        this.type = type;
    }

    public double getBalance() {
        return balance;
    }

    public void setBalance(double balance) {
        this.balance = balance;
    }

    public UserAccount getOwner() {
        return owner;
    }

    public void setOwner(UserAccount owner) {
        this.owner = owner;
    }

    public Long getOwnerId() {
        return owner != null ? owner.getId() : null;
    }

    public String getOwnerUsername() {
        return owner != null ? owner.getUsername() : null;
    }

    public Set<Computer> getOccupiedComputers() {
        return occupiedComputers;
    }

    public void setOccupiedComputers(Set<Computer> computers) {
        this.occupiedComputers = (computers != null) ? new HashSet<>(computers) : new HashSet<>();
    }

    public Set<Long> getOccupiedComputerIds() {
        if (occupiedComputers == null) return Collections.emptySet();
        return occupiedComputers.stream()
                .map(Computer::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.collectingAndThen(Collectors.toSet(), Collections::unmodifiableSet));
    }

    public void addOccupiedComputer(Computer pc) {
        if (pc != null) {
            if (this.occupiedComputers == null) {
                this.occupiedComputers = new HashSet<>();
            }
            this.occupiedComputers.add(pc);
            pc.setOccupiedBy(this);
        }
    }

    public void removeOccupiedComputer(Computer pc) {
        if (pc != null && this.occupiedComputers != null) {
            this.occupiedComputers.remove(pc);
            if (this.equals(pc.getOccupiedBy())) {
                pc.setOccupiedBy(null);
            }
        }
    }

    public boolean hasActiveComputers() {
        return occupiedComputers != null && !occupiedComputers.isEmpty();
    }

    public int getMaxComputers() {
        return type.getMaxComputers();
    }

    public boolean canAccess(ComputerType computerType) {
        return type.canAccess(computerType);
    }

    public double getDiscountPercent() {
        return type.getDiscountPercent();
    }

    private static String normalize(String value) {
        return value != null ? value.trim().toLowerCase(Locale.ROOT) : null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Player other)) return false;
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Player.class.hashCode();
    }
}
