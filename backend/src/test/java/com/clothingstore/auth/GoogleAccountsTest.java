package com.clothingstore.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

class GoogleAccountsTest {

    private static final String EMAIL = "asha@gmail.com";

    private final AccountRepository accounts = mock();
    private final FindByIndexNameSessionRepository<Session> sessions = mock();
    private final GoogleAccounts google = new GoogleAccounts(accounts, sessions);

    /** Another tab creates the account after we looked for the Google ID, but before we look for the email. */
    @Test
    void theAccountAnotherTabHasJustCreatedIsTheirOwn() {
        when(accounts.findByGoogleSubject("me")).thenReturn(Optional.empty());
        when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(Account.fromGoogle(EMAIL, "Asha", "me")));
        assertThat(google.signIn(new GoogleIdentity("me", EMAIL, true, null, "Asha"))
                        .getUsername())
                .isEqualTo(EMAIL);
        verify(accounts, never()).saveAndFlush(any());
    }

    @Test
    void anAccountOfAnotherGooglePersonIsStillRefused() {
        when(accounts.findByGoogleSubject("me")).thenReturn(Optional.empty());
        when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(Account.fromGoogle(EMAIL, "Asha", "somebody else")));
        assertThatThrownBy(() -> google.signIn(new GoogleIdentity("me", EMAIL, true, null, "Asha")))
                .isInstanceOf(GoogleAccounts.Refused.class);
    }
}
