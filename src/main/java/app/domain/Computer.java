package app.domain;

import jakarta.persistence.*;

import java.util.Locale;
import java.util.Objects;

@Entity
@Table(name = "computers")
public class Computer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(name = "name_normalized", nullable = false, unique = true, length = 100)
    private String nameNormalized;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ComputerType type = ComputerType.STANDARD;

    @Column(name = "hourly_rate", nullable = false)
    private double hourlyRate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ComputerStatus status = ComputerStatus.AVAILABLE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "occupied_by_player_id")
    private Player occupiedBy;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "specs", length = 255)
    private String specs;

    public Computer() {
    }

    public Computer(Long id, String name, ComputerType type, double hourlyRate) {
        this(id, name, type, hourlyRate, null, null);
    }

    public Computer(Long id, String name, ComputerType type, double hourlyRate, String ipAddress, String specs) {
        this.id = id;
        setName(name);
        this.type = type;
        this.hourlyRate = hourlyRate;
        this.status = ComputerStatus.AVAILABLE;
        this.ipAddress = ipAddress;
        this.specs = specs;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
        this.nameNormalized = normalize(name);
    }

    public String getNameNormalized() {
        return nameNormalized;
    }

    public ComputerType getType() {
        return type;
    }

    public void setType(ComputerType type) {
        this.type = type;
    }

    public double getHourlyRate() {
        return hourlyRate;
    }

    public void setHourlyRate(double hourlyRate) {
        this.hourlyRate = hourlyRate;
    }

    public ComputerStatus getStatus() {
        return status;
    }

    public void setStatus(ComputerStatus status) {
        this.status = status;
    }

    public Player getOccupiedBy() {
        return occupiedBy;
    }

    public void setOccupiedBy(Player occupiedBy) {
        this.occupiedBy = occupiedBy;
    }

    public Long getOccupiedByPlayerId() {
        return occupiedBy != null ? occupiedBy.getId() : null;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public String getSpecs() {
        return specs;
    }

    public void setSpecs(String specs) {
        this.specs = specs;
    }

    private static String normalize(String value) {
        return value != null ? value.trim().toLowerCase(Locale.ROOT) : null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Computer other)) return false;
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Computer.class.hashCode();
    }
}
