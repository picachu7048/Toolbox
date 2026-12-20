# Toolbox

An Android text encoder and decoder built with **Kotlin** and **Jetpack Compose**. Compare character codes and UTF-8 bytes, reverse a conversion, or inspect a Base64 string locally. The app does not request internet access.

[Install on Android](#install-on-android) · [Try an example](#try-an-example) · [Input formats](#input-formats) · [Build and run](#build-and-run) · [Tests](#tests) · [Converter source](app/src/main/java/com/example/asciibinaryapp/TextConverter.kt)

## Install on Android

**[Download Toolbox-debug.apk](https://github.com/picachu7048/Toolbox/actions/runs/50673035913/artifacts/17384209889)** · [Build and SHA-256 checksum](https://github.com/picachu7048/Toolbox/actions/runs/50673035913)

Version 1.1 (build 2) · Android 5.0 (API 21) or later · Debug build for testing · Link expires 20 March 2027 (UTC)

1. Sign in to GitHub in your phone's browser before downloading.
2. Open the APK in **Downloads** and choose **Install**.
3. Open **Toolbox**. Look for the mint toolbox with code brackets on a navy background.

If Android asks for permission to install from the browser or file manager, allow it only for this installation, then turn it off again. Leave Play Protect enabled.

**Upgrading from the 1.0 test APK**

The application ID is unchanged, but the 1.1 APK uses a different debug signing key. If you installed the earlier GitHub build, save any text you need, uninstall the old **AsciiBinaryApp** test copy and install **Toolbox**. Uninstalling clears local app data.

**Quick check**

Choose **Encode** and **Hex**, enter `नमस्ते 🔍` and tap **Convert**. Tap **Use as input** to switch to **Decode**, then **Convert** again. The result should exactly match the original text.

<details>
<summary>Verify this download or get a fresh build</summary>

The SHA-256 checksum for this APK is `9e3848f17c0da4b78323e70c0f60be10411c1841d492db8b2387449dccadb0fc`.

GitHub keeps each APK for up to 90 days. For a newer build or an expired link, open [Android checks](https://github.com/picachu7048/Toolbox/actions/workflows/android.yml?query=branch%3Amaster), choose a successful `master` run and download the APK under **Artifacts**. The repository owner can also select **Run workflow** on `master` to generate a fresh build.

</details>

## Try an example

Suppose a training log contains `U09D`. Choose **Decode** and **Base64**. Enter `U09D` or tap **Try example** with the input empty, then tap **Convert**. The result is `SOC`.

Tap **Use as input**. Toolbox moves the result into the text field and switches direction. Select **Binary** and tap **Convert** to get the three UTF-8 bytes for `SOC`.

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

## Privacy and controls

- **Clear** removes the current input, result and error. **Clear history** removes the recent activity list.
- History keeps only the mode and direction of the last three successful conversions in memory. It stores no input or output previews.
- **Paste** reads plain text when you tap it in an empty field. **Copy** sends the result to the system clipboard. Clearing the screen leaves the clipboard unchanged. Use only data you have permission to inspect, and avoid entering secrets. Base64 provides no confidentiality.
- Tap the moon or sun in the top bar to switch themes. Toolbox remembers this preference on the device.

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

[Android 15 test run for 1.1](https://github.com/picachu7048/Toolbox/actions/runs/50672349021) · 11 JVM tests and 4 Compose tests passed.

| Check | Windows PowerShell | macOS or Linux |
| --- | --- | --- |
| JVM converter tests | `.\gradlew.bat :app:testDebugUnitTest` | `sh ./gradlew :app:testDebugUnitTest` |
| Compose tests on a connected device or emulator | `.\gradlew.bat :app:connectedDebugAndroidTest` | `sh ./gradlew :app:connectedDebugAndroidTest` |

The [JVM suite](app/src/test/java/com/example/asciibinaryapp/TextConverterTest.kt) covers known values, all 128 ASCII codes, multilingual text, emoji, malformed data and legacy assignments. The [Compose tests](app/src/androidTest/java/com/example/asciibinaryapp/ToolboxScreenTest.kt) cover examples, theme changes, result reuse, invalid input, history limits and clearing.

[GitHub Actions](.github/workflows/android.yml) runs the JVM tests and builds the debug and device-test APKs. On `master`, it also verifies the debug APK signature and checks the uploaded file's SHA-256 digest. On pull requests and manual runs, the device job runs the Compose tests on an Android 15 emulator and captures the opening screen. Check the workflow artifacts for the screenshot and test report.
