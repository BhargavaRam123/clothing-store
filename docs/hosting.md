# Hosting for free: Render and Supabase

Render builds the `Dockerfile` and runs the site and API together. Supabase provides PostgreSQL and S3-style image storage. `render.yaml` holds every setting that is not secret.

## Set it up

Do this after the hosting pull request is merged into `main`. Enter secrets only on the two websites or in the script's prompts, never in Git or in a chat.

1. **Supabase project.** At https://supabase.com, sign in with GitHub and create a project in **Southeast Asia (Singapore)**, next to Render. Save the database password in a password manager. If asked, turn the **Data API** off; we do not use it.
2. **Image storage.** Under **Storage**, create a bucket named `product-images` and leave it **private**. In the storage settings, open the **S3** page, turn the S3 protocol on if it is off, and create an access key. Note the endpoint, region, access key ID and secret.
3. **Database address.** Click **Connect** and choose **Session pooler**. Note the host (ends in `pooler.supabase.com`) and the user (looks like `postgres.abcdefgh`). The direct connection will not work, because on the free plan it is IPv6 only.
4. **Render.** At https://render.com, sign in with GitHub and give it access to the `clothing-store` repository only. Choose **New > Blueprint**, pick the repository, and fill in:
   - `DB_URL`: `jdbc:postgresql://HOST:5432/postgres?sslmode=require`, with the host from step 3
   - `DB_USERNAME` and `DB_PASSWORD`: from steps 3 and 1
   - `STORE_IMAGES_ENDPOINT`, `STORE_IMAGES_REGION`, `STORE_IMAGES_ACCESS_KEY`, `STORE_IMAGES_SECRET_KEY`: from step 2
5. **First admin.** When Render shows the service as live, run `bash scripts/create-admin.sh` in Git Bash with Docker running. It works once per database. It reads `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` from `~/.clothing-store/production.env` if you have that file, and asks for them otherwise.

Every later change to `main` goes online by itself after the GitHub checks pass. To undo a bad release, use **Rollback** in Render.

## Why it is set up this way

- **One address for site and API** keeps the strict cookie rules from phase 2 and avoids CORS.
- **A private `store` schema.** Supabase can publish the `public` schema through a web API, which would bypass our access rules.
- **Visitor addresses** come from the `CF-Connecting-IP` header. Render's proxy would otherwise make every visitor look the same to the login limits. This is only safe where the proxy always overwrites that header, so it is off by default. Tested on 31 December 2026: forged versions are rejected before they reach the app, and other forged address headers are ignored.
- **A practice start during the build** saves a list of loaded classes, which makes real starts faster on a tenth of a CPU.
- **BCrypt cost 10** instead of 12 keeps logins usable on that CPU. It is the lowest OWASP recommends.

## Limits of the free plans

- The app sleeps after 15 minutes without visitors. The next visitor waits a minute or more.
- Supabase pauses a project after a week without activity. Resume it in its dashboard.
- Supabase makes **no backups** on the free plan, so do not keep anything there you cannot lose until we add our own.
- The database allows 500 MB, image storage 1 GB, and traffic 5 GB a month.
- The database connection is encrypted, but the server's certificate is not checked yet. That needs Supabase's certificate file and `sslmode=verify-full`.

This is right for learning and for showing people the shop. It is not enough for real customers.
