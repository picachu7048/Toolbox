# Toolbox

An Android app for exploring text encodings. Convert a string to character codes, binary, hexadecimal or Base64, then reverse the conversion on your device. Built with **Kotlin** and **Jetpack Compose**.

[Try an example](#try-an-example) · [Input formats](#input-formats) · [Build and run](#build-and-run) · [Source code](app/src/main/java/com/example/asciibinaryapp/MainActivity.kt)

## Try an example

Suppose a training log contains `U09D`. What text does it represent?

1. Open **AsciiBinaryApp** and select **Base64**. Scroll the row of modes sideways if needed.
2. Turn on **Reverse Mode**, enter `U09D` and tap **Convert**. The expected result is `SOC`.
3. Turn off **Reverse Mode**, replace the input with `SOC`, select **Binary** and tap **Convert**.

```text
01010011 01001111 01000011
```

Tap **Copy** to put the result on the clipboard. The app also has a **Dark Mode** switch and shows previews of the three most recent conversions.

## Input formats

To decode the letter `S`, turn on **Reverse Mode** and enter the value in the middle column.

| Mode | Output for `S` | How to enter more than one character in reverse |
| --- | --- | --- |
| ASCII | `S = 83` | One decimal assignment per line |
| Binary | `01010011` | Separate binary values with spaces |
| Hex | `S = 53` | One hexadecimal assignment per line |
| Decimal | `S = 83` | Same format as ASCII |
| Base64 | `Uw==` | Paste the Base64 encoding of the entire string |

**Hex example**

To recover `SOC`, select **Hex**, enable **Reverse Mode** and paste these three lines.

```text
S = 53
O = 4F
C = 43
```

The parser reads the number after the first `=` on each line. A plain sequence such as `53 4F 43` produces no visible result.

## Build and run

Clone the repository and open its root directory in Android Studio.

```sh
git clone https://github.com/picachu7048/Toolbox.git
cd Toolbox
```

Use **JDK 17** for Gradle and install **Android SDK Platform 35** and **Build Tools 35.0.0**. Sync the project, then run the `app` configuration on an emulator or device. The app declares a minimum of **API 21** and targets **API 35**.

For a debug APK, run the Gradle wrapper from the repository root.

| Platform | Command |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :app:assembleDebug` |
| macOS or Linux | `sh ./gradlew :app:assembleDebug` |

Look for `app/build/outputs/apk/debug/app-debug.apk` after a successful build.

[App configuration](app/build.gradle.kts) · [Kotlin 2.0.21 and Android Gradle Plugin 8.10.0](gradle/libs.versions.toml) · [Gradle 8.11.1](gradle/wrapper/gradle-wrapper.properties)

## Behavior and limitations

- **Character handling.** ASCII and Decimal both display Kotlin `Char` values. The numeric modes operate on UTF-16 code units. For example, `é` becomes `E9` in Hex, while its UTF-8 bytes are `C3 A9`. Base64 uses UTF-8 for text input.
- **Invalid input.** Numeric decoders can silently skip malformed entries. In Binary reverse mode, `01000001 bad 01000010` yields `AB`. The assignment format also loses a literal `=` during a round trip. Check the original data before relying on a result.
- **Privacy.** The app keeps conversion history in memory and previews up to 20 characters each of input and output. **Copy** puts the full result on the system clipboard. Use only sample data or text you have permission to inspect. Keep passwords, tokens and private logs out of the app. Base64 does not protect confidential data.

## Checking changes

The current [unit test](app/src/test/java/com/example/asciibinaryapp/ExampleUnitTest.kt) checks arithmetic and the [instrumented test](app/src/androidTest/java/com/example/asciibinaryapp/ExampleInstrumentedTest.kt) checks the package name. Neither exercises the converters.

For a manual check, encode `SOC` in each mode, copy the output, paste it into the input field, enable **Reverse Mode** and tap **Convert**. Verify that the result is `SOC`. Then try the malformed binary input above to check how the app handles partial results.

The [conversion functions](app/src/main/java/com/example/asciibinaryapp/MainActivity.kt#L224-L250) live below the Compose UI in `MainActivity.kt`. The [app manifest](app/src/main/AndroidManifest.xml) declares the launcher activity and requests no internet permission.
