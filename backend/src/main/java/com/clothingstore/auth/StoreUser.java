package com.clothingstore.auth;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

/** The signed-in user. Stored in the session, so changes must stay compatible with serialVersionUID. */
class StoreUser extends User implements SignedIn {

    private static final long serialVersionUID = 1L;

    private final UUID id;
    private final String fullName;
    private final Role role;

    StoreUser(Account account) {
        super(
                account.getEmail(),
                Objects.requireNonNullElse(account.getPasswordHash(), ""),
                List.of(new SimpleGrantedAuthority("ROLE_" + account.getRole())));
        this.id = account.getId();
        this.fullName = account.getFullName();
        this.role = account.getRole();
    }

    @Override
    public UUID getId() {
        return id;
    }

    String getFullName() {
        return fullName;
    }

    Role getRole() {
        return role;
    }
}
