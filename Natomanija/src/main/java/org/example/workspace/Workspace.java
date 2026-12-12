package org.example.workspace;


import jakarta.persistence.*;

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
}
