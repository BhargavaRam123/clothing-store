-- Google's permanent ID for a person. Emails can change hands; this never does.
alter table account add column google_subject varchar(255);
alter table account add constraint account_google_subject_key unique (google_subject);

-- People who sign in with Google have no password here.
alter table account alter column password_hash drop not null;
alter table account add constraint account_can_log_in
    check (password_hash is not null or google_subject is not null);
