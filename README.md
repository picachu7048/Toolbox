<h1 align="center">🧰 Toolbox 3.0</h1>

<p align="center"><a href="https://picachu7048.github.io/#toolbox"><strong>View Toolbox 3.0 on my portfolio</strong></a></p>

<p align="center"><strong>Medium</strong> &nbsp;·&nbsp; <a href="https://medium.com/@picachuarmy199114/why-a-50-mib-transfer-turned-critical-in-my-android-soc-lab-42ad28901999">Why a 50 MiB Transfer Turned Critical in My Android SOC Lab</a></p>

<p align="center">
  <strong>Offline Android toolkit for SOC training</strong><br>
  Review logs, trace alerts to source lines and export incident reports from your phone.
</p>

<p align="center">
  <a href="https://github.com/picachu7048/Toolbox/releases/download/v3.0/Toolbox-3.0-debug.apk"><img alt="Download APK" src="https://img.shields.io/badge/Download_APK-087B61?style=for-the-badge&amp;logo=android&amp;logoColor=white"></a>
  <a href="https://github.com/picachu7048/Toolbox/releases/tag/v3.0"><img alt="Release notes" src="https://img.shields.io/badge/Release_notes-2563B5?style=for-the-badge&amp;logo=github&amp;logoColor=white"></a>
  <a href="https://github.com/picachu7048/Toolbox/actions/runs/51159188551"><img alt="Build and device checks" src="https://img.shields.io/badge/Build_and_device_checks-6243A8?style=for-the-badge&amp;logo=githubactions&amp;logoColor=white"></a>
</p>

<p align="center">
  <strong>Android 5.0+</strong> &nbsp;·&nbsp; 10.6 MiB &nbsp;·&nbsp; Debug build 3.0 (5) &nbsp;·&nbsp; No internet permission
</p>

<p align="center">
  <a href="#try-a-case">📱 Quick start</a> &nbsp;·&nbsp;
  <a href="#firewall-demo">🔍 Firewall demo</a> &nbsp;·&nbsp;
  <a href="#tools">🛠️ Tools</a> &nbsp;·&nbsp;
  <a href="#build-and-run">⚙️ Build</a> &nbsp;·&nbsp;
  <a href="#tests">🧪 Tests</a>
</p>

## 💻 Tech Stack

![Android](https://img.shields.io/badge/Android-077C67?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7952C8?style=for-the-badge&logo=kotlin&logoColor=white)
![Java](https://img.shields.io/badge/Java-B9451B?style=for-the-badge&logo=openjdk&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-1A60CA?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![SQLite](https://img.shields.io/badge/SQLite-18688C?style=for-the-badge&logo=sqlite&logoColor=white)
![Gradle](https://img.shields.io/badge/Gradle-254751?style=for-the-badge&logo=gradle&logoColor=white)

## Try a case

<table>
<tr>
<td width="28%" align="center" valign="middle">
<a href="https://github.com/user-attachments/assets/5918b1af-7991-49cc-af17-fb61f8de3d88"><img width="188" src="https://github.com/user-attachments/assets/5918b1af-7991-49cc-af17-fb61f8de3d88" alt="Toolbox 3.0 on Android showing the empty case register, Investigate logs and Try example"></a>
</td>
<td valign="middle">

### Five failed logins, then a success

Start with the built-in sample. The same source appears in all six events. Toolbox flags the sequence for **High** priority review.

1. **Analyze** · On Home, tap **Try example → Analyze log**.
2. **Check the evidence** · Open **Show event trace → Key event**. Use **Show raw lines** to compare the account, IP and time with the original records.
3. **Record a decision** · Tap **Create incident**. The draft starts as **Pending** and excludes identifiers and raw lines. Set the severity, add a sanitized note and choose **Pending**, **True positive** or **False positive**. Tap **Save incident**.
4. **Review and export** · In **Cases**, search for the incident, edit it and close it when appropriate. **Save PDF** and **Save CSV** export the filtered list.

</td>
</tr>
</table>

**Check the dashboard.** Home shows open and closed totals. High risk counts open High and Critical cases. The severity chart includes all saved cases.

## Download for Android

[**Download Toolbox 3.0 APK**](https://github.com/picachu7048/Toolbox/releases/download/v3.0/Toolbox-3.0-debug.apk) · [Release notes](https://github.com/picachu7048/Toolbox/releases/tag/v3.0) · [Build and emulator results](https://github.com/picachu7048/Toolbox/actions/runs/51159188551)

This debug build is for training and testing. Keep version 2.1 installed if it contains cases you need. The two versions use separate case registers.

<details>
<summary><strong>🔐 Verify the APK and check upgrade compatibility</strong></summary>

SHA-256 for the APK above

```text
11ff2f1040b82440b2392b5e36de7916f5d9c2ef4451a23709762ee5a086c930
```

The debug package is `com.example.asciibinaryapp.v3`, so 2.1 can stay installed. The new debug app has an independent, initially empty case register. Original cases remain in 2.1. Do not uninstall a copy containing data you need. A same-package upgrade signed with the same key migrates the existing SQLite register.

</details>

## Firewall demo

**Why does one outbound transfer raise a Critical alert?** The sample links the transfer to a host that just recorded a successful SSH login after repeated failures.

1. Open the [eight-line firewall log](app/src/test/resources/dummy_firewall_breach.txt) and select **Download raw file**.
2. In Toolbox, choose **Investigate logs → Import file → Analyze log**.
3. Follow the source lines in the report and compare the events below.

| Lines | Event | What to check |
| :---: | --- | --- |
| 1 | HTTPS allowed | The record contains no authentication result. |
| 2–4 | Three connection attempts denied | The destination is the same across ports 22, 445 and 3389. |
| 5–6 | 25 SSH failures followed by one success | The account and endpoints match. The reported failure rate is **96.2%**. |
| 7 | 50 MiB outbound transfer allowed | The previous login destination is now the source of the transfer. |
| 8 | IPS block | The endpoints, protocol and destination port match the transfer. |

> [!TIP]
> **Change one field.** In a copy of the sample, change the source address on line 7 to a different private host. Run the analysis again. The login alert should remain, but the Critical correlation should disappear.

**Analyst decision.** Check authentication records, endpoint activity and transfer logs before concluding that an account was compromised or data was stolen. An IPS block alone cannot establish host containment.

### Rule scope and limits

Toolbox displays up to 100 findings by priority. It works on supplied records and provides no live monitoring or automatic containment.

<details>
<summary><strong>Parser limits, correlation thresholds and coverage</strong></summary>

- **Import size** · One record per physical line. File import supports up to 64 KiB of UTF-8. Paste supports up to 65,536 UTF-16 units. Keep original logs separate.
- **Firewall fields** · IPv4 firewall inputs support flat key/value rows, simple one-line JSON fields and single-line CSV with named headers. Use action, src, dst, dpt and optional proto, user, attempts, status, msg, bytes_out and rule. Use an ISO timestamp with offset at the start of the row or a timestamp field. CSV headers count toward input lines. Nested objects and multiline CSV are outside the supported format.
- **Timing and matching** · Time-based firewall rules sort by timestamp and retain physical line numbers. Each correlation stage allows up to five minutes. Missing timestamps disable cross-row firewall links. Repeated failures need five attempts. A success needs explicit authentication evidence and matching source, destination, account and port. Five distinct accounts produce a possible spraying signal. Three distinct denied destination ports produce a scan lead.
- **Outbound traffic** · The outbound rule uses a minimum of 10 MiB per allowed record from a private IPv4 address to a nonprivate destination, with local and multicast exclusions. A large record alone is Medium. A transfer from a host with the preceding suspicious login sequence is Critical. Volumes sum flagged records and can include repeated exports. Validate legitimate backups and organizational thresholds.
- **Windows and web records** · Selected Windows IDs provide review leads for log clearing, policy changes, account creation, group changes, services, scheduled tasks and Defender events. Verify provider and change authorization. Web checks inspect common access log request targets or method, path and status fields for selected SQL, script and traversal patterns. HTTP status alone cannot establish exploitation.
- **Coverage** · Coverage counts recognized rows. Below 50% coverage a low or absent signal becomes Unknown. Stronger findings remain visible with a coverage warning. This heuristic does not measure real-world accuracy. The engine does not infer malware, C2, lateral movement or service disruption from a port alone.
- **Further reading** · Reference material includes [Windows audit policy](https://learn.microsoft.com/en-us/windows-server/identity/ad-ds/plan/security-best-practices/advanced-audit-policy-configuration), [Defender event IDs](https://learn.microsoft.com/en-us/defender-endpoint/troubleshoot-microsoft-defender-antivirus) and [MITRE ATT&CK](https://attack.mitre.org/techniques/T1110/). Mappings are investigation leads.

</details>

### Import a training file

Open [Toolbox-lab.txt](samples/Toolbox-lab.txt) and choose **Download raw file**. Import it under **Tools → Log analysis**. Expect 10 lines, 6 failures, 2 successes, 2 distinct IPv4 addresses, 1 URL and 1 hash candidate. Only 192.0.2.18 matches the high-priority rule.

Use **File integrity** with SHA-256 to check the raw file. Its digest differs from the example hash inside the log. Editing the text or changing line endings will also change the result.

```text
55c3c0fd843b900b0944fdf500d39835bc225b1b8578a2a88501f43db69ac119
```

## Tools

| Feature | What it does |
| --- | --- |
| **Log analysis** | Reviews authentication, firewall, selected Windows and web records pasted as text or imported from a UTF-8 file up to 64 KiB |
| **IOC extractor** | Deduplicates IPv4 addresses, HTTP(S) URLs and 32, 40, 64 or 128 digit hexadecimal candidates |
| **URL review** | Checks the parsed host, user information, HTTP, literal IPs, punycode, port, length and subdomains locally |
| **Hash generator** | Calculates SHA-256 or SHA-512 for exact UTF-8 text |
| **File integrity** | Streams a selected file and compares its digest with your trusted reference |
| **Password strength** | Shows length and pattern feedback for a masked, fictional sample |
| **Converter** | Encodes and decodes ASCII, Binary, Hex, Decimal and Base64 |
| **Cases** | Stores reviewed incidents locally in SQLite with search, status filters and PDF or CSV export |
| **App lock** | Offers biometric or device credential authentication on supported devices |

### How to interpret the results

For standalone authentication records use oldest first, one event per line. Toolbox recognizes selected SSH messages, Windows 4625/4624 event IDs, login phrases and authentication status fields. Explicit source fields take precedence. A single IPv4 may serve as source when no destination is labeled. Each combination of source, account and destination has its own failure count. A missing identifier must match a missing identifier. A login success resets only its own count.

| Input pattern | Expected review |
| --- | --- |
| 15 failures followed by one matching success | High, suspected successful brute force, 93.8% failure rate |
| Same failures, success for a different named user or source | Medium, repeated failures without a matching success |
| 20 failures and a success with no IP or account | High review priority with an attribution warning. The events may be unrelated |
| Unrecognized text | Unable to classify. Check the log format |

<details>
<summary><strong>🧪 Reproduce the 16-line login test</strong></summary>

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

</details>

The report includes the authentication totals, decision evidence, [MITRE ATT&CK T1110](https://attack.mitre.org/techniques/T1110/) when relevant and recommended checks. Five failures reach Medium. A later matching success raises the priority to High. This is a triage rule. Verify the time span, MFA, host, account owner and post-login activity before concluding compromise. Standalone login strings use file order without a time window. The parser also accepts the explicit summary `15 failed login attempts followed by 1 successful login` as reported information. Use the summary or the raw records to avoid counting a sequence twice.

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

<details>
<summary><strong>Hex examples and legacy text formats</strong></summary>

For **Hex**, both `53 4F 43` and the following older Toolbox output decode to `SOC`.

```text
S = 53
O = 4F
C = 43
```

Toolbox checks that each label matches its numeric value. Legacy Hex and Decimal assignments describe UTF-16 code units. New Hex, Binary, Decimal and Base64 output uses UTF-8 bytes. For example, `é` becomes `C3 A9` in Hex and `195 169` in Decimal. ASCII rejects characters outside its seven-bit range and displays whitespace and controls as escaped labels such as `\x20 = 32`.

</details>

### When a conversion fails

- `01000001 bad 01000010` reports a problem at position 2. Toolbox discards the entire conversion.
- `FF` represents a byte that cannot stand alone in UTF-8. Toolbox decodes text and cannot open arbitrary binary files.
- For binary input saved by older versions, re-encode the original non-ASCII text. The new decoder expects eight bits per UTF-8 byte.

## Build and run

```sh
git clone -b v3.0 https://github.com/picachu7048/Toolbox.git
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

[**View the v3.0 build and device checks**](https://github.com/picachu7048/Toolbox/actions/runs/51159188551) · [Java regression suite](qa/run.sh) · [Android workflow](.github/workflows/android.yml)

Run `sh qa/run.sh` on JDK 17 or 21 for **130 offline Java scenarios**. The suite accepts an alternate eight-line fixture path as its first argument. It covers the Java analysis core separately from Kotlin integration, Android UI and storage. A passing scenario count is limited to the supplied examples and thresholds.

| Check | Windows PowerShell | macOS or Linux |
| --- | --- | --- |
| JVM tests | `.\gradlew.bat :app:testDebugUnitTest` | `sh ./gradlew :app:testDebugUnitTest` |
| Android tests | `.\gradlew.bat :app:connectedDebugAndroidTest` | `sh ./gradlew :app:connectedDebugAndroidTest` |

The [unit tests](app/src/test/java/com/example/asciibinaryapp) cover conversions, event correlation, format validation, URL review and digest comparisons. The [instrumentation tests](app/src/androidTest/java/com/example/asciibinaryapp) exercise UI flows, database persistence, bounded file input and report generation. Run them on a dedicated test device or emulator with no personal data. The Android document tests supply a simulated picker response and use a real temporary content URI. The lock test checks startup protection and screen capture restriction. The OS picker, biometric enrollment and live credential challenge still require a physical check.

[GitHub Actions](.github/workflows/android.yml) builds the app and runs the JVM tests. The 3.0 branch, pull requests and manual runs also use an Android 15 emulator. The APK job verifies the APK signature, launcher label and artifact digest.

> [!IMPORTANT]
> Check biometric enrollment, lock behavior, the document picker and exported reports on the intended physical phone before relying on them.

---

[👤 Raj Kumar](https://github.com/picachu7048) &nbsp;·&nbsp; [🛡️ Wazuh SOC Home Lab](https://github.com/picachu7048/Wazuh-SOC-Home-Lab) &nbsp;·&nbsp; [📐 Legacy 2.1 design notes](docs/PROJECT.md)
