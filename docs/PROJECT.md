# Toolbox 2.1 | Project design and validation

**Proposed title**  
Toolbox, an offline Android application for security log review and incident reporting

This is an engineering reference for the prototype. Confirm the project scope with your academic guide. Document your own contribution, including any AI assistance, and collect your own evaluation evidence.

## Problem and scope

A student investigating a small lab log needs to identify unusual login sequences, inspect candidate indicators and record an explainable decision. Copying log lines into an online converter can expose sensitive data. Toolbox performs analysis locally, then lets the student decide what belongs in a case.

The single user is a learner or analyst with permission to examine the input. The unit of analysis is one ordered text sample. The app has no collector, background monitoring service, remote lookup or account database.

## Requirements and acceptance checks

| ID | Requirement | Observable result |
| --- | --- | --- |
| R1 | Review text or a user-selected UTF-8 file | Count failures and successes, trace repeated failures and explain whether a later success matches the same identity |
| R2 | Extract candidate indicators | Show unique IPv4 addresses, web URLs and hash-shaped strings |
| R3 | Inspect an HTTP or HTTPS URL | Show the parsed host and explain any matching structural flags without opening it |
| R4 | Hash text and verify files | Display SHA-256 or SHA-512, reject invalid reference lengths and show match or mismatch |
| R5 | Give offline passphrase feedback | Mask a fictional example and explain length or common-pattern limitations |
| R6 | Manage incidents | Create, search, revise, classify, close and delete a saved record |
| R7 | Summarize and export cases | Dashboard reflects saved cases. A PDF or CSV contains the filtered register |
| R8 | Protect access | Authenticate before changing app lock. Require authentication after the activity stops when enabled |
| R9 | Preserve text conversion | Round-trip supported formats and reject malformed input |

## Context and data flow

The document picker is controlled by Android. A provider chosen by the user may itself sync files to a cloud account. Select a local folder for sensitive work.

```mermaid
flowchart TD
    U["Analyst"] -->|"Authorized input and decisions"| T["Toolbox"]
    F["Android document picker"] -->|"Selected text or file stream"| T
    T -->|"Findings and charts"| U
    T -->|"Requested report"| F
    A["Android authentication"] -->|"Unlock result"| T
```

### Level 1 | Investigation and reporting

```mermaid
flowchart TD
    I["1. Read input"] --> A["2. Analyze in memory"]
    A -->|"Selected summary"| R["3. Review and classify"]
    R -->|"Explicit save"| D[("Private SQLite register")]
    D --> S["4. Filter or aggregate"]
    S --> O["5. Show dashboard or export"]
```

### Level 2 | Ordered log processing

```mermaid
flowchart TD
    L["2.1 Read next nonblank line"] --> P["2.2 Extract indicators, source and account"]
    P --> E{"2.3 Event type"}
    E -->|"Failure"| F["Increment identity counter"]
    E -->|"Success"| S["Check threshold and reset counter"]
    E -->|"Other"| R["2.4 Retain event trace and indicators"]
    F --> R
    S --> R
```

### Login evidence model

The detector reads the sample in file order. It skips blank lines and retains the original line numbers. It first checks labeled Windows Event IDs or a leading 4625 or 4624. It also recognizes common login phrases, SSH password events, and lines with an authentication marker and a status, result or outcome field. Failure phrases win conflicting phrase matches. The extractor keeps candidate indicators even on unclassified lines.

1. Prefer an explicit source field or an SSH `from` address. If none is recognized, use the first valid IPv4 candidate. Check this assumption when a line contains multiple addresses.
2. Track each exact pair of source and account separately. A missing field stays missing. A record with only an account can match another record with only that account. An IP-only record cannot complete the sequence for a named user. If both identifiers are missing, the detector tracks anonymous events in a separate counter and warns that the events may be unrelated.
3. Each failure increments one counter. On success, read that counter before resetting it. Five or more failures reach Medium. A subsequent matching success reaches High. A high-priority anonymous sequence always carries an attribution warning. The highest priority remains visible in the report. No recognized events gives an unclassified result.
4. Show the strongest matched sequence first. Each trace entry carries a physical line number, available time, source, account, outcome and counts before and after the event. The optional raw preview is limited to 512 characters per line. A new analysis starts from zero.
5. A single explicit summary such as `15 failed login attempts followed by 1 successful login` is labeled as reported data. It contributes to totals and creates a separate illustrative sequence. It cannot complete another account’s streak. Supply a summary or its original events to avoid double-counting.

For 15 failures followed by one success, the failure rate is 15 / 16 = 93.75%, displayed as 93.8%. This rate describes the supplied events. It does not estimate the likelihood of compromise. The report maps relevant alerts to [MITRE ATT&CK T1110](https://attack.mitre.org/techniques/T1110/). The analyst must verify the account, MFA, host and post-login activity before assigning a verdict.

The parser assumes one event per line. It does not sort by timestamp, apply a time window or decode multi-line Windows XML exports. Format changes, shared IPs, missing fields or unsupported usernames can change attribution. Use the trace to check the parser against the original file.

## Data design

One analyst uses one device. The only persistent application entity is an incident. Raw files and candidate sets are transient. The dashboard is computed from the incident list and has no separate table.

```mermaid
erDiagram
    INCIDENTS {
        INTEGER id PK
        TEXT title
        TEXT source
        TEXT severity
        TEXT verdict
        INTEGER closed
        TEXT notes
        INTEGER created
    }
```

| Column | Meaning and constraint |
| --- | --- |
| id | Automatically assigned integer primary key |
| title | Required, trimmed, at most 100 characters in the form |
| source | Manual or the originating tool |
| severity | Low, Medium or High |
| verdict | Pending, True positive or False positive |
| closed | 0 for open, 1 for closed. Status and verdict are independent |
| notes | Up to 2,000 characters. Review summaries before saving |
| created | Epoch milliseconds, displayed in UTC |

SQLite handles individual writes. Updates and deletes use a bound ID. Preferences hold the theme and lock setting. Password examples, file contents, paths, raw logs and URL strings are never inserted automatically. An analyst can still type sensitive information into notes. Clearing a record does not recall exported copies.

## Modules

| Kotlin file | Responsibility |
| --- | --- |
| MainActivity.kt, Workbench.kt | Activity lifecycle, navigation, dashboard, case refresh |
| SecurityTools.kt, Analysis.kt | File picker, bounded text import, streaming digests and local analysis |
| IncidentStore.kt, CaseScreens.kt | SQLite, editing, filtering, PDF pagination and quoted CSV |
| AppLock.kt | AndroidX biometric prompt, screen lock fallback and secure window |
| TextConverter.kt, ConverterControls.kt | Character conversions, validation and reusable controls |

## Reproducible lab exercise

1. Use **Home** and **Try example**. The built-in data uses a documentation IP and example.org.
2. Choose **Analyze log**. Expect five failures, a later success and high review priority.
3. Replace the success address with 198.51.100.9 and analyze again. Expect medium priority because the sources differ.
4. Restore the sample, inspect the evidence and choose **Create incident**. Explain what extra evidence you would need before deciding the verdict.
5. Save the case. Check that the dashboard open count increases. Close it and verify that the closed count increases.
6. Export only closed cases to PDF and CSV. Open both with a local viewer and compare them against the register.
7. Generate a hash of the text abc. Compare it with the digest of a UTF-8 file containing exactly those three bytes. Add a newline to the file and check for a mismatch.

## Validation plan

The JVM suite exercises all converter modes, login classification, evidence redaction and the utility functions. Android instrumentation checks the UI, SQLite reopen and delete, bounded input, report bytes and access gate. Document tests intercept the Android chooser result and use temporary content URIs. They do not operate the system picker or enroll biometrics. See the README for commands. Record the commit, device, OS version, expected result, actual result and evidence for each manual check.

| Manual check | Acceptance criterion |
| --- | --- |
| Lock enabled on an enrolled phone | Authentication is required after leaving the app. Cancellation keeps content covered |
| Device without an available authenticator | The user sees setup guidance and the lock remains disabled |
| File picker cancelled or permission lost | No unauthorized read, no false success |
| Multilingual case notes and a long PDF | Check wrapping, legibility and page breaks in the actual viewer |
| CSV with quotes, newlines and a leading equals sign | Fields remain grouped. Inspect untrusted exports as text before using a spreadsheet |
| Airplane mode and small display | Tools work with local data and actions remain reachable by scrolling |

## Limitations and future work

The access gate does not encrypt SQLite or reports. Use sanitized lab inputs. Only saved records survive recreation reliably. The case list is intended for small registers. Future work could add timestamp-aware correlation, structured event import, encrypted case storage and a measured evaluation on labeled samples. Track precision and recall using independently reviewed cases before claiming detection accuracy.
