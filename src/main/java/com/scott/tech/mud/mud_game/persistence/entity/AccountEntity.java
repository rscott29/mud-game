package com.scott.tech.mud.mud_game.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.lang.NonNull;

import java.time.Instant;
import java.util.Objects;

/**
 * JPA entity for a player account.
 *
 * Mapped to the {@code accounts} table (created by Flyway V1 migration).
 */
@Entity
@Table(name = "accounts")
public class AccountEntity {

    @Id
    @Column(name = "username", nullable = false, length = 50)
    private String username;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "is_god", nullable = false)
    private boolean god;

    @Column(name = "is_moderator", nullable = false)
    private boolean moderator;

    protected AccountEntity() {}

    public AccountEntity(String username, String passwordHash, Instant createdAt) {
        this.username     = username;
        this.passwordHash = passwordHash;
        this.createdAt    = createdAt;
        this.failedAttempts = 0;
    }

    /** Account and profile repositories share the same lowercase username key. */
    public static @NonNull String usernameKey(String username) {
        return Objects.requireNonNull(username.toLowerCase());
    }

    public String  getUsername()     { return username; }
    public String  getPasswordHash() { return passwordHash; }
    public Instant getCreatedAt()    { return createdAt; }
    public Instant getLockedUntil()  { return lockedUntil; }
    public int     getFailedAttempts(){ return failedAttempts; }
    public boolean isGod()           { return god; }
    public boolean isModerator()     { return moderator; }

    public void setPasswordHash(String passwordHash)   { this.passwordHash = passwordHash; }
    public void setLockedUntil(Instant lockedUntil)    { this.lockedUntil = lockedUntil; }
    public void setFailedAttempts(int failedAttempts)  { this.failedAttempts = failedAttempts; }
    public void setGod(boolean god)                    { this.god = god; }
    public void setModerator(boolean moderator)        { this.moderator = moderator; }
}
