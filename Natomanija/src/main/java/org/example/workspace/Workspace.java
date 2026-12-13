package org.example.workspace;


import jakarta.persistence.*;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "workspaces")
public class Workspace {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 100)
    private String name;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OutputNotation notation = OutputNotation.SHARPS;

    @ElementCollection
    @CollectionTable(name = "workspace_preferred_keys", joinColumns = @JoinColumn(name = "workspace_id"),
            uniqueConstraints = @UniqueConstraint(name = "uk_workspace_preferred_key", columnNames = {"workspace_id", "key_name"}))
    @Column(name = "key_name", nullable = false, length = 3)
    private Set<String> preferredKeys = new HashSet<>();

    public Workspace() {
    }

    public Workspace(String name) {
        this.name = name;
    }

    public Workspace(String name, OutputNotation notation) {
        this.name = name;
        this.notation = notation;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public OutputNotation getNotation() {
        return notation;
    }

    public void setNotation(OutputNotation notation) {
        this.notation = notation;
    }

    public Set<String> getPreferredKeys() {
        return Set.copyOf(preferredKeys);
    }

    public void setPreferredKeys(Set<String> keys) {
        preferredKeys.clear();
        preferredKeys.addAll(keys);
    }
}
