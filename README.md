<img src="fastlane/metadata/android/en-US/images/icon.png" width="96" alt="">

# Contacts

A contacts app for Android. No account, no tracking, no ads.

## What it does

- Everyone on your phone and in your accounts: favourites on top, A to Z
  with the letters at the edge, search by name, number, email or company,
  filters by label or by recent changes.
- Birthdays and anniversaries of the week on top, with a message or a
  call in one tap.
- A date opens your calendar; a yearly reminder can be added there.
- A person's page: call, message or email them in your phone and
  messaging apps; every number, address and date with its label; the
  calls with them and blocking in Dialer; an encrypted or video call in
  SMS with people who have its chat; when you last called and wrote.
- What your phone does for each person: their ringtone, their vibration,
  their colour on calls and messages, their calls sent to voicemail.
- Every field Android keeps, photos framed in a circle or a ready picture
  (origami, illustrations, patterns), pronouns, the account to save in.
  A person already saved is offered while you type a new one.
- A picture from your gallery set as a contact's photo.
- A person's page in their own colours, from their photo.
- Your own card, shared as a QR code, or by touching another phone with
  Contacts; you choose what it gives. QR codes and paper business cards
  scanned into a new contact, read on the phone.
- Posters: how a person fills the screen when they call, in Dialer.
- Keep in touch: a reminder for people you have not called or written to
  for a while, and numbers you talk with often but never saved.
- Private contacts: kept only in Contacts, sealed on the phone; your phone
  and messaging apps still show their name, no other app sees them.
- Favourites on the home screen as a widget; a person's page, a call or a
  message pinned there too.
- Share a contact as a card, or several at once.
- Choose several people to share, merge, label, message or delete them
  together; people saved twice found and merged.
- A long press on a person, a favourite or a number gives its actions:
  call, message, copy, set as default.
- Labels, with a message or an email to everyone in them.
- Deleted contacts kept 30 days in an encrypted trash, back in one tap;
  changes taken back to an earlier day.
- Every contact in one encrypted file only your passphrase opens, to
  bring them to a new phone without any account.
- Contacts can be locked behind your fingerprint, face or PIN.
- Contact cards from a file, a message or the SIM card; all your contacts
  saved to a file.
- When another app adds or opens a contact, Contacts answers and goes
  back to it.
- Light and dark themes in your wallpaper's colours; two panes on a
  tablet.

Works best with [Dialer](https://github.com/213YaZ786/Dialer) and
[SMS](https://github.com/213YaZ786/SMS), and with any phone and messaging app.

## Install

Android 12 or newer. Install and update it with
[Store](https://github.com/213YaZ786/Store), or download the APK from
[Releases](https://github.com/213YaZ786/Contacts/releases).

## Check the file

Each release gives the file's SHA-512 and SHA-256 and the SHA-256 of the certificate that signed it.

- The file: `sha512sum Contacts-<version>.apk` must give the release's line.
- The certificate: `apksigner verify --print-certs Contacts-<version>.apk` must give `f006b86dadc9be1c68deab3f53500dc04f7cb03a69d5bbd79daa0cad8160431b`.
- Where it was built: `gh attestation verify Contacts-<version>.apk -R 213YaZ786/Contacts`.

## Privacy

Contacts stay in Android's own contacts and in your accounts (Google,
CardDAV), where your other apps find them. The app connects only to
GitHub, to check for its own updates and, once on your tap, to fetch the
data that reads business cards. With Store on the phone, one permission
lets Contacts tell Store when it opens and when you leave it, and Store
keeps it up to date. Private contacts and the lock screen never show in
screenshots, recordings or casting.

## Thanks

MIT. Phone numbers: libphonenumber (Apache 2.0). QR codes: ZXing
(Apache 2.0). Camera: CameraX (Apache 2.0). Text reading: Tesseract and
Tesseract4Android (Apache 2.0). Encryption: Bouncy Castle (MIT). Ready profile pictures: Chromium's
default user images (BSD, Copyright The Chromium Authors). Letter rail:
index-scrollbar by mooalot (MIT, Copyright (c) 2018). Screens kept out of
screenshots: Mihon (Apache 2.0). Icons: Material Icons (Apache 2.0).
