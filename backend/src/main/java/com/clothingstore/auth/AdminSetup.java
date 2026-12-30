package com.clothingstore.auth;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * One-time command that creates the first admin and then stops. It only exists when
 * STORE_SETUP_ADMIN_EMAIL is set, and refuses to run once an admin exists.
 */
@Component
@ConditionalOnProperty("store.setup.admin.email")
class AdminSetup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSetup.class);

    private final AccountService accounts;
    private final Validator validator;
    private final ConfigurableApplicationContext context;
    private final RegisterRequest admin;

    AdminSetup(
            AccountService accounts,
            Validator validator,
            ConfigurableApplicationContext context,
            @Value("${store.setup.admin.email}") String email,
            @Value("${store.setup.admin.password}") String password) {
        this.accounts = accounts;
        this.validator = validator;
        this.context = context;
        this.admin = new RegisterRequest("Store admin", email, password);
    }

    @Override
    public void run(ApplicationArguments args) {
        var violations = validator.validate(admin);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        accounts.createFirstAdmin(admin);
        log.info("First admin created. Stopping; start the application normally now.");
        context.close();
    }
}
