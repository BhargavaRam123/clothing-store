package com.clothingstore.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.clothingstore.IntegrationTest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@IntegrationTest
class AdminSetupIT {

    @Autowired
    private AccountService accounts;

    @Autowired
    private Validator validator;

    @Autowired
    private ApplicationContext application;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvcTester mvc;

    private final ConfigurableApplicationContext context = mock();

    @AfterEach
    void removeAdmins() {
        jdbc.update("delete from account where role = 'ADMIN'");
    }

    @Test
    void createsAnAdminWhoCanEnterTheAdminAreaAndThenStops() {
        var email = Browser.newEmail();
        setup(email, Browser.PASSWORD).run(null);
        verify(context).close();

        var browser = new Browser(mvc);
        assertThat(browser.login(email, Browser.PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        // 404 means the security rules let the admin through; no admin pages exist yet.
        assertThat(browser.get("/api/v1/admin/anything")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void refusesToCreateASecondAdmin() {
        setup(Browser.newEmail(), Browser.PASSWORD).run(null);
        var second = Browser.newEmail();
        assertThatThrownBy(() -> setup(second, Browser.PASSWORD).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already exists");
        assertThat(jdbc.queryForObject("select count(*) from account where email = ?", Integer.class, second))
                .isZero();
    }

    @Test
    void refusesAWeakPassword() {
        assertThatThrownBy(() -> setup(Browser.newEmail(), "short").run(null))
                .isInstanceOf(ConstraintViolationException.class)
                .hasMessageNotContaining("short");
        verify(context, never()).close();
    }

    @Test
    void isNotPartOfANormalStart() {
        assertThat(application.getBeansOfType(AdminSetup.class)).isEmpty();
    }

    private AdminSetup setup(String email, String password) {
        return new AdminSetup(accounts, validator, context, email, password);
    }
}
