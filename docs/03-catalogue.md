# Phase 3: catalogue

**Prices are whole paise.** Decimal numbers in computers cannot represent every amount exactly (0.1 + 0.2 is not 0.3), so money is stored as integers and only turned into rupees for display.

**Stock belongs to a size and colour**, not to a product. Admins send a change such as "+5" and the database applies it in one statement. Sending a new total would erase any sale made while the admin was typing. The table itself also refuses negative stock.

**Two admins editing one product.** Each product has a version number. Saving sends the version you started from, and if it has moved on, the save is refused instead of silently overwriting the other person's work. This is called optimistic locking.

**Uploaded images are redrawn, never stored as received.** That proves the file is a picture, drops anything hidden in it, removes the GPS position phones record, and keeps pages fast. The size is checked from the header first, because a tiny file can unpack into gigabytes.

**Image storage speaks the S3 protocol**, so AWS, Oracle and others work by changing settings. The bucket is private and images are served through the app with a one-year cache, which a CDN can use later. Locally we use S3Mock, because MinIO, the usual choice, was archived in 2026.

**Search uses PostgreSQL's built-in full-text index.** It understands that "shirts" matches "shirt". A separate search server would be one more thing to run, and is not worth it at this size.

**Products are archived, not deleted**, so past orders will always point to something. Web addresses do not change when a product is renamed.

**Admin endpoints are checked automatically.** `AdminEndpointsIT` asks Spring for every admin address and confirms customers and visitors are refused, so a new endpoint cannot be forgotten.

## Known limits
- Search matches whole words, so "shir" finds nothing. Indian-language text is matched exactly, without word forms.
- Uploads accept JPEG and PNG, not WebP or the HEIC format iPhones use by default.
- If the app stops between storing a file and saving its record, an unused file stays in storage. That wastes a little space and is otherwise harmless.
