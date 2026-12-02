package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.entity;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.OperatingSystem;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;


@Entity
@Table(name = "applications")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class ApplicationJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_by_id", nullable = false)
    private Long createdById;

    @Column(name = "created_by_name")
    private String createdByName;

    @Column(name = "created_by_email")
    private String createdByEmail;
    // -----------------------------------------------------------

    @Column(nullable = false, length = 255)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private String sshUser;

    @Column(nullable = false)
    private String sshPassword;

    @Column(name = "ssh_public_keys", columnDefinition = "TEXT")
    private String sshPublicKeys;

    // Nulo em aplicações antigas: tratado como OperatingSystem.LEGACY_DEFAULT
    @Enumerated(EnumType.STRING)
    @Column(name = "operating_system", length = 20)
    private OperatingSystem operatingSystem;

    @Column(name = "hostname", length = 63)
    private String hostname;

    private String ipAddress;

    @Column(name = "vm_id")
    private Integer vmId;

    @Column(name = "management_enabled")
    private Boolean managementEnabled;

    // Nulos em aplicações antigas: tratados como VmSize.LEGACY
    @Column(name = "cpu_cores")
    private Integer cpuCores;

    @Column(name = "memory_mb")
    private Integer memoryMb;

    @Column(name = "disk_gb")
    private Integer diskGb;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "last_deployed_at")
    private LocalDateTime lastDeployedAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) this.createdAt = LocalDateTime.now();
        if (this.updatedAt == null) this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}