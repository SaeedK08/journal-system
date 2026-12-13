package com.saeed.user.auth;

import com.saeed.user.common.security.Role;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "users")
public class User {
    @Id
    private UUID id;

    @Column(nullable = false, length = 60)
    private String firstName;

    @Column(nullable = false, length = 60)
    private String lastName;

    @Column(unique=true,nullable=false)
    private String email;

    @Column(nullable=false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable=false)
    private Role role;

    @Column(unique=true, nullable=false)
    private String fhirId;

    protected User() {}

    public User(UUID id, String firstName, String lastName, Role role, String email, String passwordHash, String fhirId) {
        this.id = id;
        this.firstName = firstName;
        this.lastName = lastName;
        this.role = role;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fhirId = fhirId;
    }

    public User(String firstName, String lastName, Role role, String email, String passwordHash, String fhirId) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.role = role;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fhirId = fhirId;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public String getFhirId() {
        return fhirId;
    }

    public void setId(UUID id) {
        this.id = id;
    }


    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public void setFhirId(String fhirId) {
        this.fhirId = fhirId;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public void setFhirPatientId(String fhirId) {
        this.fhirId = fhirId;
    }
}
