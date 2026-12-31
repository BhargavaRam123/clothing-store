package com.clothingstore.auth;

import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class AccountService implements UserDetailsService {

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;

    AccountService(AccountRepository accounts, PasswordEncoder passwordEncoder) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
    }

    /** Public signup. The role is fixed here and never read from the request. */
    void registerCustomer(RegisterRequest request) {
        create(request, Role.CUSTOMER);
    }

    void createFirstAdmin(RegisterRequest request) {
        if (accounts.existsByRole(Role.ADMIN)) {
            throw new IllegalStateException("An admin already exists; setup can only run once");
        }
        create(request, Role.ADMIN);
    }

    @Override
    public StoreUser loadUserByUsername(String email) {
        return accounts.findByEmail(normalize(email))
                // Google accounts have no password. Treated like an unknown email, so nobody can tell.
                .filter(account -> account.getPasswordHash() != null)
                .map(StoreUser::new)
                .orElseThrow(() -> new UsernameNotFoundException("No such account"));
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private void create(RegisterRequest request, Role role) {
        var account = new Account(
                normalize(request.email()),
                request.fullName().strip(),
                passwordEncoder.encode(request.password()),
                role);
        try {
            accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            // The database decides, so two simultaneous signups cannot both succeed.
            if (e.getCause() instanceof ConstraintViolationException violation
                    && "account_email_key".equals(violation.getConstraintName())) {
                throw new EmailAlreadyUsedException(e);
            }
            throw e;
        }
    }
}
