# Phase 2: accounts

**Sessions, not JWTs.** The browser holds a random session ID; the session itself is in PostgreSQL. Logout therefore takes effect immediately, and logins survive a restart. A JWT stays valid until it expires, even after logout, unless you add server storage anyway.

**The session cookie is locked down.** `HttpOnly` hides it from scripts, `Secure` keeps it on HTTPS, and the `__Host-` prefix stops other subdomains from planting one. `CookieIT` checks this over real HTTP, because Spring's simulated server ignores these settings. The local profile uses a plain cookie because it runs on HTTP.

**CSRF protection.** Browsers attach cookies automatically, so another site could try to submit a form as our customer. Every change must also carry a token in a header, which other sites cannot read. Angular adds it for us.

**Passwords** are hashed with BCrypt (cost 12). The rule is length, 12 to 72 characters, with no symbol requirements. BCrypt only reads 72 bytes, so longer ones are refused instead of silently cut.

**Access is denied by default.** `SecurityConfig` lists what is public, everything under `/api/v1/admin/` needs the admin role, and anything else needs a login. Angular's admin guard is only for convenience; the server enforces the rule.

**Signup can only create customers.** The role is set in code and never read from the request. The first admin comes from a one-time command (see the README).

**Rate limits** are counted in PostgreSQL in one atomic statement, so they hold under simultaneous requests and across servers. In 15 minutes: 10 logins per account and address, 50 per account, 100 per address. Signups: 20 per address per hour. The per-address limits are generous because mobile networks put many people behind one address.

## Known limits
- Signup reveals whether an email already has an account. Hiding that needs email verification, which waits for email sending in phase 7. So does "forgot password".
- Rate limits use the connection's address and ignore `X-Forwarded-For`, because anyone can forge it. Behind CloudFront every visitor would look the same, so **phase 6 must configure trusted proxies before launch**.
- A role change applies at the next login, because the role is stored in the session.
