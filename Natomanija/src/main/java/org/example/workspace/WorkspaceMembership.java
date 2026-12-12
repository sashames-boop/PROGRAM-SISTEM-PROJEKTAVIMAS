package org.example.workspace;

import jakarta.persistence.*;
import org.example.library.User;

@Entity
@Table(name = "workspace_memberships",
        uniqueConstraints = @UniqueConstraint(name = "uk_workspace_memberships_workspace_user",
                columnNames = {"workspace_id", "user_id"}))
public class WorkspaceMembership {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private WorkspaceRole role;

    public WorkspaceMembership() {
    }

    public WorkspaceMembership(User user, Workspace workspace, WorkspaceRole role) {
        this.user = user;
        this.workspace = workspace;
        this.role = role;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Workspace getWorkspace() {
        return workspace;
    }

    public WorkspaceRole getRole() {
        return role;
    }
}
