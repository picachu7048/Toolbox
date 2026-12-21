# Toolbox 2.1

An offline Android toolkit for reviewing security training logs and documenting incidents. Import a small text file, inspect the evidence, classify an incident and export a report. Built with Kotlin, Jetpack Compose, SQLite and AndroidX Biometric.

[Install](#install-on-android) · [Try a case](#try-a-case) · [Tools](#tools) · [Project design](docs/PROJECT.md) · [Build](#build-and-run) · [Tests](#tests)

## Install on Android

**[Download Toolbox-debug.apk](https://github.com/picachu7048/Toolbox/actions/runs/50722675895/artifacts/17405411859)** · [Verified Android build](https://github.com/picachu7048/Toolbox/actions/runs/50722675895)

Version 2.1 (build 4) · Android 5.0 or later · Debug APK for testing · Link expires 21 March 2027 (UTC)

1. Sign in to GitHub on your phone, download the APK and open it from **Downloads**.
2. If Android asks for permission to install from that browser or file manager, grant it only for this installation. Leave Play Protect enabled.
3. Open **Toolbox** from the launcher. The home screen shows the case overview.

**Before replacing Toolbox 2.0**

This debug build uses the same application ID and a different signing certificate. Android cannot install it over the previous GitHub test APK. First export **All** cases as CSV and PDF, copy both outside the app and check that the files open. Uninstalling erases the private register. Toolbox does not restore exported cases automatically. Keep the old copy if you need its live database.

<details>
<summary>Verify the APK or find a fresh build</summary>

SHA-256 of this download

```text
7263ce64cdd5dd5520e6f48380181f6aea312e5eb49fe1b3927cc5259d3cb979
```

GitHub retains this artifact for up to 90 days. For another build, open [Android checks](https://github.com/picachu7048/Toolbox/actions/workflows/android.yml?query=branch%3Amaster) and select a successful master run that includes the APK. Check its own digest before installation. A new build may have a different debug certificate.

</details>

## Try a case

1. Choose **Home → Try example → Analyze log**. The synthetic log contains five failed logins followed by a successful login from the same source. The app flags it for high-priority review.
2. Tap **Show event trace → Key event**. Check the account, IP and time against the original evidence. **Show raw lines** reveals an on-device preview. **Create incident** starts a Pending case without identifiers or raw lines.
3. Set the severity, add a sanitized note and choose **Pending**, **True positive** or **False positive**. Tap **Save incident**.
4. In **Cases**, search for the incident, tap it to edit, and mark it closed when appropriate. **Save PDF** and **Save CSV** export the filtered list.
5. Return to **Home** to compare open and closed totals. High risk counts open high-severity cases. The severity chart covers all saved cases.

The [design notes](docs/PROJECT.md) cover the data flow, schema, acceptance checks and a demonstration with a different source address.

### Import a training file

Open [Toolbox-lab.txt](samples/Toolbox-lab.txt) and choose **Download raw file**. Import it under **Tools → Log analysis**. Expect 10 lines, 6 failures, 2 successes, 2 distinct IPv4 addresses, 1 URL and 1 hash candidate. Only 192.0.2.18 matches the high-priority rule.

Use **File integrity** with SHA-256 to check the raw file. Its digest differs from the example hash inside the log. Editing the text or changing line endings will also change the result.

```text
55c3c0fd843b900b0944fdf500d39835bc225b1b8578a2a88501f43db69ac119
```

## Tools

| Feature | What it does |
| --- | --- |
| Log analysis | Reviews ordered login events pasted as text or imported from a UTF-8 file up to 64 KiB |
| IOC extractor | Deduplicates IPv4 addresses, HTTP(S) URLs and 32, 40, 64 or 128 digit hexadecimal candidates |
| URL review | Checks the parsed host, user information, HTTP, literal IPs, punycode, port, length and subdomains locally |
| Hash generator | Calculates SHA-256 or SHA-512 for exact UTF-8 text |
| File integrity | Streams a selected file and compares its digest with your trusted reference |
| Password strength | Shows length and pattern feedback for a masked, fictional sample |
| Converter | Encodes and decodes ASCII, Binary, Hex, Decimal and Base64 |
| Cases | Stores reviewed incidents locally in SQLite with search, status filters and PDF or CSV export |
| App lock | Offers biometric or device credential authentication on supported devices |

### How to interpret the results

Input is oldest first, one event per line. Toolbox recognizes selected SSH messages, Windows 4625/4624 event IDs, login phrases and authentication status fields. Explicit source fields take precedence over the first IPv4 address. Each distinct source and account pair has its own failure count. A missing identifier must match a missing identifier. A login success resets only its own count.

| Input pattern | Expected review |
| --- | --- |
| 15 failures followed by one matching success | High, suspected successful brute force, 93.8% failure rate |
| Same failures, success for a different named user or source | Medium, repeated failures without a matching success |
| 20 failures and a success with no IP or account | High review priority with an attribution warning. The events may be unrelated |
| Unrecognized text | Unable to classify. Check the log format |

**Reproduce the regression.** Paste the following synthetic records in **Tools → Log analysis**, then tap **Analyze log**. The report should point to line 16, with a counter change from 15 to 0. Replace the last username with `guest` to check the second row.

```text
10:00:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:01:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:02:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:03:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:04:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:05:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:06:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:07:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:08:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:09:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:10:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:11:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:12:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:13:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:14:00 src_ip=192.0.2.55 user=demo action=login status=failed
10:15:00 src_ip=192.0.2.55 user=demo action=login status=success
```

The report includes the authentication totals, decision evidence, [MITRE ATT&CK T1110](https://attack.mitre.org/techniques/T1110/) when relevant and recommended checks. Five failures reach Medium. A later matching success raises the priority to High. This is a triage rule. Verify the time span, MFA, host, account owner and post-login activity before concluding compromise. Timestamps are displayed as supplied without enforcing a time window. The parser also accepts the explicit summary `15 failed login attempts followed by 1 successful login` as reported information. Use the summary or the raw records to avoid counting a sequence twice.

The app lists up to 40 candidates per type and counts the full set. An extracted string is only a lead. A URL with no flags can still be malicious. A digest match only establishes agreement with the supplied reference.

### Privacy and responsible use

- Analyze only your own data, authorized evidence or training samples. Use fictional password examples. Toolbox does not contact websites, query reputation feeds or request internet access.
- The document picker can present cloud providers. Choose a local folder to keep files on the phone.
- Only explicitly saved cases go into the private database. Drafts and tool inputs can be lost on rotation or recreation. The converter history keeps the last three modes and directions in memory.
- Enable **App lock** on Home after setting up a supported biometric or screen lock. Authentication is required for lock changes and after leaving the app. Screen capture is restricted while the lock is enabled.
- The access gate does not encrypt the database or exported reports. Keep secrets out of notes and clipboard data. Shared exports remain available after you delete a case. Uninstalling removes the local register.

## Converter

Open **Converter → Decode → Base64**, enter `U09D` and tap **Convert**. The result is `SOC`. Tap **Use as input** to reverse direction, select **Binary**, and convert again.

```text
01010011 01001111 01000011
```

## Input formats

In **Decode**, paste the encoded value into the input field. Spaces, tabs and line breaks can separate numeric values.

| Mode | Encoding of `S` | Accepted input for Decode |
| --- | --- | --- |
| ASCII | `S = 83` | One labeled character per line, or numbers from 0 to 127 |
| Binary | `01010011` | Exactly eight bits per byte |
| Hex | `53` | Two hex digits per byte, in either case |
| Decimal | `83` | Unsigned UTF-8 bytes from 0 to 255 |
| Base64 | `Uw==` | Standard Base64 with optional padding and line breaks |

For **Hex**, both `53 4F 43` and the following older Toolbox output decode to `SOC`.

```text
S = 53
O = 4F
C = 43
```

Toolbox checks that each label matches its numeric value. Legacy Hex and Decimal assignments describe UTF-16 code units. New Hex, Binary, Decimal and Base64 output uses UTF-8 bytes. For example, `é` becomes `C3 A9` in Hex and `195 169` in Decimal. ASCII rejects characters outside its seven-bit range and displays whitespace and controls as escaped labels such as `\x20 = 32`.

### When a conversion fails

- `01000001 bad 01000010` reports a problem at position 2. Toolbox discards the entire conversion instead of returning a partial result.
- `FF` represents a byte that cannot stand alone in UTF-8. Toolbox decodes text and cannot open arbitrary binary files.
- For binary input saved by older versions, re-encode the original non-ASCII text. The new decoder expects eight bits per UTF-8 byte.

## Build and run

```sh
git clone https://github.com/picachu7048/Toolbox.git
cd Toolbox
```

Open the project in Android Studio. Use **JDK 17** for Gradle, **Android SDK Platform 35** and **Build Tools 35.0.0**. Sync the project and run the `app` configuration on an emulator or device. The [app configuration](app/build.gradle.kts) declares a minimum of API 21 and targets API 35.

To build from the project root with the SDK configured, run the included Gradle wrapper.

| Platform | Debug build |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :app:assembleDebug` |
| macOS or Linux | `sh ./gradlew :app:assembleDebug` |

The debug APK appears at `app/build/outputs/apk/debug/app-debug.apk` after a successful build.

## Tests

[Android 15 validation](https://github.com/picachu7048/Toolbox/actions/runs/50721753249) · 32 JVM tests and 17 Android 15 tests passed.

| Check | Windows PowerShell | macOS or Linux |
| --- | --- | --- |
| JVM tests | `.\gradlew.bat :app:testDebugUnitTest` | `sh ./gradlew :app:testDebugUnitTest` |
| Android tests | `.\gradlew.bat :app:connectedDebugAndroidTest` | `sh ./gradlew :app:connectedDebugAndroidTest` |

The [unit tests](app/src/test/java/com/example/asciibinaryapp) cover conversions, event correlation, format validation, URL review and digest comparisons. The [instrumentation tests](app/src/androidTest/java/com/example/asciibinaryapp) exercise UI flows, database persistence, bounded file input and report generation. Run them on a dedicated test device or emulator with no personal data. The Android document tests supply a simulated picker response and use a real temporary content URI. The lock test checks startup protection and screen capture restriction. The OS picker, biometric enrollment and live credential challenge still require a physical check.

[GitHub Actions](.github/workflows/android.yml) builds the app and runs the JVM tests. Pull requests and manual runs also use an Android 15 emulator. The master build verifies the APK signature, launcher label and artifact digest. Check biometric enrollment, lock behavior, the document picker and exported reports on the intended physical phone before relying on them.
