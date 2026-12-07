# Ivy Loans

A small, focused Android app for keeping track of **loans and debts** — money you borrowed and money you lent.

Ivy Loans is extracted from [Ivy Wallet](https://github.com/Ivy-Apps/ivy-wallet), the open-source money manager, and keeps the original loans UI and behavior. It is a standalone app that does one thing: it records loans, repayments, interest and the running totals.

## Features

- Track money you **owe** and money you are **owed**
- Record full or partial repayments
- Add interest and increase/decrease records
- Mark loans as completed and reorder the list
- Multi-currency amounts, using the currency of the hidden default account
- Material 3 theming (light/dark/AMOLED) inherited from Ivy Wallet
- Optional backups to the user's own Google Drive ([setup](docs/GOOGLE_DRIVE.md))

There is intentionally **no wallet/account setup**. The app creates a single hidden default account the first time it starts and binds all loans to it. You only ever see loans.

## Building

Requirements:

- JDK 17+
- Android SDK with `compileSdk 35` and `build-tools 35.0.0`

Then:

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

### Building on Linux ARM64

The Android Gradle Plugin ships `aapt2` for x86_64 Linux only. On an ARM64 host you can either build with the SDK installed for x86_64 under emulation, or run a `linux/arm64` Android SDK container and wrap `aapt2` with `qemu-x86_64`:

```bash
./gradlew :app:assembleDebug \
  -Pandroid.aapt2FromMavenOverride=/path/to/aapt2-wrapper
```

where the wrapper execs `qemu-x86_64 -L /path/to/amd64-root <sdk>/build-tools/35.0.0/aapt2 "$@"`.

## Project structure

- `app` – application entry point, single screen navigation (loans + loan details)
- `feature/loans` – loans and loan-details screens and view models
- `shared/*` – data, domain, navigation and UI infrastructure
- `temp/legacy-code`, `temp/old-design` – reused Ivy Wallet modules that the loans feature depends on

## License

Ivy Loans is free software licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE).

It is a derivative work of [Ivy Wallet](https://github.com/Ivy-Apps/ivy-wallet) by the Ivy Apps team and contributors. The original copyright and license notices are preserved.
