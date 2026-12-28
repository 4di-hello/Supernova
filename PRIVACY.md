# Privacy policy

Effective 22 December 2026. This policy covers both editions of Super Launcher
(`com.supernova.launcher`) on Google Play, F-Droid and GitHub.

## In short

Super Launcher collects no personal data. It has no analytics, ads, accounts
or tracking. The launcher processes your data on your device.

The offline edition on F-Droid and GitHub has no internet permission.
Starting with v0.3.7, the online edition on Google Play and GitHub includes
Android’s internet permission (`INTERNET`). In v0.3.7, the launcher makes
no network requests of its own. Web searches still open in your browser.

## What Super Launcher reads locally

Each of these is used only on the device, only for the feature named, and
most are off until you turn the feature on.

| Access | Used for | When it is asked for |
| --- | --- | --- |
| Installed apps (`QUERY_ALL_PACKAGES`) | Showing your apps in the drawer, on the home screen and in search, and the Activities picker | Granted at install |
| Contacts (`READ_CONTACTS`) | Contacts in search results and the feed's contacts card | Only when you turn on contact search or that card |
| Calendar (`READ_CALENDAR`) | The feed's upcoming events card and the optional local At-a-glance banner | Only when you add that card or enable the banner |
| Notification access | Notification badges, notifications in an app's long-press menu, the feed's media card, and the optional local At-a-glance banner | Only when you turn on one of these |
| Accessibility service | Locking the screen, opening Recent apps and opening Quick settings from a gesture. It reads no screen content and nothing you type | Only after you agree in Super Launcher's dialog and switch it on in Android's settings |
| Device admin (force lock only) | Locking the screen from a gesture, as an alternative to the accessibility service. It can't wipe data or change passwords | Only if you choose this lock method |
| Biometrics / screen lock (`USE_BIOMETRIC`) | Unlocking locked folders, Hidden apps settings, and locked layouts when you enable biometric protection | Only when you turn on folder locking or biometric gates; verified by Android locally |
| Local weather broadcasts | Showing weather in the optional At-a-glance banner from Breezy Weather on-device (Gadgetbridge broadcast, zero network access) | Only when you enable the At-a-glance banner |
| Phone (`CALL_PHONE`) | Direct dial shortcuts placed on the home screen | The first time you tap one |
| Post notifications | The "Test notification badge" row in Settings | Only when you tap that row |
| Private space apps (`ACCESS_HIDDEN_PROFILES`) | Showing Android 15+ private space apps while Super Launcher is your home app | Granted at install |
| Set wallpaper, close apps, request uninstall | Setting a wallpaper you picked, the optional Close app row, and uninstalling an app you chose | Granted at install; used only when you take that action |

## What Super Launcher stores locally

Your layout, settings, icons, folders, drawer groups, automatic backups and
a crash log are kept in Super Launcher's private app storage on your phone.
Uninstalling Super Launcher, or clearing its storage, deletes them.
If you enable scheduled external auto-backups, Super Launcher writes rolling JSON
snapshots only inside the folder you explicitly chose via Android's Storage
Access Framework.

## When something leaves your phone

Other apps and Android may send data off your device when you use these features.

- **Web search.** Tapping a web search result opens your browser with your
  query on the search engine you picked. From then on that search engine's
  and that browser's privacy policies apply.
- **Sharing.** Export backup (plain JSON or optional AES-256-GCM password-encrypted)
  and Share crash log hand a file to the app you
  choose. The crash log holds the error, the app version and the device
  model, and is sent only if you share it. If you ran Test notification
  badge, it also holds how many notifications each app had, with every app
  but Supernova named only by a code made with a random value that never
  leaves your phone, so it can't be turned back into the app's name; only
  profiles known not to be the private space are counted. A shared file is
  deleted from Supernova's storage once it is an hour old, the next time
  the home screen or Settings opens.
- **Backups to a folder you pick.** Export backup can ask for a password, and
  then the file is encrypted (AES-256-GCM, key from your password). Without one
  it is plain text. Automatic backups to a folder (Settings) are always plain
  text and keep the last few files named `supernova-auto-<date>.json`: they
  hold your layout, names and search tags, and whatever syncs that folder
  (Nextcloud, Syncthing, a cloud drive) then holds them too. Only files with
  that name are ever replaced or deleted there. A forgotten backup password
  can't be recovered.
- **Report an issue** opens a new GitHub issue in your browser with the app
  version, Android version and device model filled in. You can edit or
  remove these before posting.
- **Android backup.** If Android's own backup is on, it may back up your
  Super Launcher layout and settings or copy them to a new phone. It goes to the
  cloud only end-to-end encrypted with your screen lock. Search history,
  app usage, automatic snapshots and crash logs stay in local app storage.

## Children

Super Launcher is not aimed at children and collects no data from anyone.

## Changes

Changes to this policy are published in this file in the source repository,
with a new effective date. Its history is public.

## Contact

Questions: open an issue at https://github.com/tanujnotes/Supernova/issues.
