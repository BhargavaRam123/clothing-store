# Signing in with Google

**How it works.** The visitor goes to Google, proves who they are there, and comes back with a code that works once. Our server swaps the code for a signed statement from Google and starts a normal session, the same as after a password login. We never see the Google password, and we throw Google's access tokens away because we only want to know who somebody is. The protocol work is done by Spring Security, with protection against stolen or replayed codes (state, nonce and PKCE).

**People are recognised by Google's permanent ID (`sub`), not their email.** Emails can change or be given to somebody else.

**Same email, existing account.** Our own signup does not check who owns an email. A stranger could register yours, wait for you to arrive with Google, and share your account. So when Google proves who owns the mailbox, the account goes to that person, **its old password is removed and every old session ends**. The rules are strict:

- Only when Google itself controls the mailbox: a `gmail.com` address or a company account managed by Google. For other addresses, Google's "verified" may be years old, so an existing account is left alone.
- Never for admin accounts. A typing mistake in the admin's email must not give the shop away.
- Never when another Google account is already linked.

In those cases people see "This email already has an account here. Please log in the way you did before."

## Try it on your PC

`docker compose --profile app up -d --build` starts a pretend Google (`dev/google/server.mjs`) where you can sign in as anybody.

## Switch it on online

1. Open https://console.cloud.google.com/auth/clients, choose or create a project, and fill in the app name and your email when asked. Choose **External** users.
2. Create a client of type **Web application** with this redirect URI, exactly: `https://<your site>/api/v1/auth/callback/google`
3. Google shows the client secret only once. In Render, under **Environment**, add `STORE_GOOGLE_CLIENT_ID` and `STORE_GOOGLE_CLIENT_SECRET`.

We ask only for name and email, so Google requires no app review. Until its optional brand check is done, Google may show the site's address instead of the shop's name. To switch Google login off again, remove the two settings; people who only use Google then cannot log in until it is back.

## Known limits
- Somebody who had a password and then uses Google can only use Google afterwards. "Forgot password" in phase 7 will let them set a new one.
- Google can delete clients that nobody uses for six months. It sends an email first.
