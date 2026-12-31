package com.clothingstore.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Decides which account a person from Google gets. This is where accounts could be stolen, so it is strict. */
@Service
class GoogleAccounts {

    /** The reason is shown to the person through the login page. */
    static class Refused extends RuntimeException {

        private static final long serialVersionUID = 1L;

        Refused(String reason) {
            super(reason);
        }
    }

    private static final Logger log = LoggerFactory.getLogger(GoogleAccounts.class);

    private final AccountRepository accounts;
    private final FindByIndexNameSessionRepository<? extends Session> sessions;

    GoogleAccounts(AccountRepository accounts, FindByIndexNameSessionRepository<? extends Session> sessions) {
        this.accounts = accounts;
        this.sessions = sessions;
    }

    @Transactional
    StoreUser signIn(GoogleIdentity google) {
        var known = accounts.findByGoogleSubject(google.subject());
        if (known.isPresent()) {
            return new StoreUser(known.get());
        }
        if (!google.emailVerified()) {
            throw new Refused("unverified");
        }
        var email = AccountService.normalize(google.email());
        var existing = accounts.findByEmail(email).orElse(null);
        if (existing == null) {
            return new StoreUser(
                    accounts.saveAndFlush(Account.fromGoogle(email, google.displayName(), google.subject())));
        }
        if (google.subject().equals(existing.getGoogleSubject())) {
            return new StoreUser(existing); // Another tab created it a moment ago.
        }
        // An admin account is too valuable to hand over because of a matching email.
        if (existing.getRole() == Role.ADMIN || existing.getGoogleSubject() != null || !google.ownsMailbox()) {
            throw new Refused("exists");
        }
        return new StoreUser(takeOver(existing, google.subject()));
    }

    /**
     * Signing up never proved who owns the email, so a stranger may have registered it first and be waiting.
     * Google has now proved it: remove the old password and end every session that used it.
     */
    private Account takeOver(Account account, String subject) {
        account.linkGoogle(subject);
        accounts.saveAndFlush(account);
        sessions.findByPrincipalName(account.getEmail()).keySet().forEach(sessions::deleteById);
        log.info("Account {} now signs in with Google; its password was removed", account.getId());
        return account;
    }
}
