# Security Policy

## Threat Model & Offline Invariant

Outflow is a single-user, offline-first personal finance Android app (`io.github.abhijithreji.outflow`). All financial data stays on the user's device unless the user explicitly exports a report or backup via Android's Storage Access Framework (SAF).

- **No network access:** Release builds must never declare or merge `android.permission.INTERNET`. This invariant is enforced in CI against the merged release manifest.
- **Database encryption:** Room uses Zetetic `sqlcipher-android` with a randomly generated 32-byte passphrase wrapped by an app-specific Android Keystore AES-256-GCM key. Only the wrapped passphrase and metadata live in app-private DataStore.
- **App Lock:** Optional 4–6 digit PIN verified with `PBKDF2WithHmacSHA256` (unique 16-byte random salt, ≥120,000 iterations, constant-time comparison) plus optional `BIOMETRIC_STRONG`. PIN lockout cooldowns persist across process restarts and reboots. Forgotten PIN recovery uses Android system credential verification (`DEVICE_CREDENTIAL` on API 30+, `KeyguardManager` on API 26–29).
- **Portable backups (`.etbackup`):** AES-256-GCM (12-byte random nonce, 128-bit tag) with keys derived via `PBKDF2WithHmacSHA256` (16-byte random salt, 600,000 iterations for format v1). Plain JSON export shows an explicit plaintext warning.
- **Safety Snapshots:** Last two rollback copies stored encrypted with a separate Keystore AES-256-GCM key inside app-private, backup-excluded storage.
- **Screen & OS backup protection:** `FLAG_SECURE` on sensitive activities and `SecureFlagPolicy.SecureOn` on app-owned modal sheets/dialogs by default (opt-out available in Settings). `android:allowBackup="false"` with explicit cloud/device-transfer exclusions for database, DataStore, keys, and snapshots.
- **Notifications & logs:** Lock-screen notifications stay generic without amounts or payee names. Financial data, keys, and passphrases are never logged or committed to Git.

## Out of Scope

Because Outflow has no backend, accounts, or cloud sync, attacks requiring physical access to an unlocked device with disabled app lock or compromised OS/root integrity are outside the app's threat boundary.

## Reporting a Vulnerability

Please report security issues privately using **GitHub Security Advisories** on [`Abhijith-Reji/Outflow`](https://github.com/Abhijith-Reji/Outflow/security/advisories/new).

Do **not** open a public issue or attach personal backups (`.etbackup`), database files, passphrases, signing keystores, or real financial records. Include:

- Outflow version / commit SHA and Android API level.
- Minimal reproduction steps using mock data only.
- Expected vs. actual security behavior and potential impact.

I will acknowledge reports promptly and coordinate a fix before public disclosure.
