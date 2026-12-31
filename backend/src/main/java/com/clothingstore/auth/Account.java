package com.clothingstore.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.util.UUID;

@Entity
class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String email;
    private String fullName;
    private String passwordHash;
    private String googleSubject;

    @Enumerated(EnumType.STRING)
    private Role role;

    protected Account() {}

    Account(String email, String fullName, String passwordHash, Role role) {
        this.email = email;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    /** Always a customer, like everybody who signs up. */
    static Account fromGoogle(String email, String fullName, String googleSubject) {
        var account = new Account(email, fullName, null, Role.CUSTOMER);
        account.googleSubject = googleSubject;
        return account;
    }

    void linkGoogle(String subject) {
        this.googleSubject = subject;
        this.passwordHash = null;
    }

    UUID getId() {
        return id;
    }

    String getEmail() {
        return email;
    }

    String getFullName() {
        return fullName;
    }

    String getPasswordHash() {
        return passwordHash;
    }

    String getGoogleSubject() {
        return googleSubject;
    }

    Role getRole() {
        return role;
    }
}
