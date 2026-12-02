package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.entity;

import com.ifsp.gru.oficinas4.infra.automa_infra.Configuration.StringListConverter;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "resources")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class ResourceJpaEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_by_id")
    private Long createdById;

    @Column(name = "created_by_name")
    private String createdByName;

    @Column(name = "created_by_email")
    private String createdByEmail;

    @ManyToOne(optional = false)
    @JoinColumn(name = "resource_type_id")
    private ResourceTypeJpaEntity resourceType;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 50)
    private String version;

    @Column(name = "code_snippet", columnDefinition = "TEXT")
    @Convert(converter = StringListConverter.class)
    private List<String> codeSnippet;

    @Column(name = "kind", length = 20)
    private String kind;

    @Column(name = "ansible_tasks", columnDefinition = "TEXT")
    private String ansibleTasks;

    private Boolean active = true;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;


}
