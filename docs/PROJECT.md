# Toolbox 2.0 | Project design and validation

**Proposed title**  
Toolbox, an offline Android application for security log review and incident reporting

This is an engineering reference for the prototype. Confirm the project scope with your academic guide. Document your own contribution, including any AI assistance, and collect your own evaluation evidence.

## Problem and scope

A student investigating a small lab log needs to identify unusual login sequences, inspect candidate indicators and record an explainable decision. Copying log lines into an online converter can expose sensitive data. Toolbox performs analysis locally, then lets the student decide what belongs in a case.

The single user is a learner or analyst with permission to examine the input. The unit of analysis is one ordered text sample. The app has no collector, background monitoring service, remote lookup or account database.

## Requirements and acceptance checks

| ID | Requirement | Observable result |
| --- | --- | --- |
| R1 | Review text or a user-selected UTF-8 file | Count failures and successes, identify a repeated source and a subsequent success |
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
    L["2.1 Read next nonblank line"] --> P["2.2 Extract candidates and first source IPv4"]
    P --> E{"2.3 Event type"}
    E -->|"Failure"| F["Increment source counter"]
    E -->|"Success"| S["Check threshold and reset counter"]
    E -->|"Other"| R["2.4 Retain counts and candidate sets"]
    F --> R
    S --> R
```

For each nonblank line, extract unique indicators. Treat the first valid IPv4 as the source. Recognize a limited set of login phrases and standalone 4625 and 4624 tokens. A line matching both rules counts as a failure. A line without an address affects totals only. Iterate in the supplied order. At five failures for a source since its last success, record that source for medium priority. A subsequent success from that source raises the sample to high priority and resets its counter. A previous flag stays visible for the rest of that sample.

There is no timestamp window or per-account correlation. An address shared by several users can produce a false positive. Changing addresses or using unfamiliar log syntax can cause a missed event. A low priority result is not a clean bill of health.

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

The JVM suite exercises the converter and pure analysis functions. Android instrumentation exercises the UI, SQLite reopen and delete, bounded input and report bytes. See the README for commands. Record the commit, device, OS version, expected result, actual result and evidence for each manual check.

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
