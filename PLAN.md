# Android-first plan for a violin practice app

The player opens a short violin score, sets the tempo and tuning reference, starts a count-in, and plays while the app highlights their place in the music. After the take, the app shows which notes were sharp or flat, which started early or late, and which were missed or couldn’t be measured confidently.

The phone listens through its microphone to an acoustic violin or an amplified instrument’s speaker. The first implementation targets Android. The development instructions below are for Ubuntu 24.04 on x86-64.

## What to build first

| Milestone | What to build | How we’ll know it works |
|---|---|---|
| **1. Run the starter app and score on the emulator** | Bundle Twinkle, Twinkle, Little Star in A major and implement the landscape score, count-in, and beat highlight described below. | The exercise opens on an Android emulator and advances from the four-beat count-in to the last measure. |
| **2. Run on a real phone** | Create a native Android app with Kotlin and Jetpack Compose. Add a microphone permission flow and a simple input level meter. | The app installs from Android Studio, responds to a bowed note, and stops listening when the session ends or the app leaves the foreground. |
| **3. Build the tuner** | Detect one pitch at a time, show the note name and sharp/flat offset in cents, and save an adjustable A4 reference. Start at **440 Hz**. A proposed initial range is **415–466 Hz** in **1 Hz** steps. | With A4 set to 442 Hz, a known 442 Hz tone reads near zero cents. At 440 Hz, the same tone reads about **8 cents sharp**. Test all four open strings, G3, D4, A4, and E5. |
| **4. Expand score and metronome support** | Bundle short **MusicXML** exercises. Display the staff, highlight the current position, and add adjustable BPM, a one-bar count-in, a visual beat indicator, and an optional click. | The highlight and beat indicator stay aligned through notes and rests in a full exercise. A tempo change updates both. |
| **5. Score a practice take** | Align detected note attacks with the score. Report pitch in cents and onset timing in milliseconds. Show results by note, with explicit states for missed notes and low-confidence audio. | In a known exercise, an intentionally late note is marked late, a flat note is marked flat, and skipping a note doesn’t shift the results for the rest of the piece. |
| **6. Validate on hardware** | Test with real violin playing and reference audio. Tune the detection and feedback on the primary phone, then repeat on a second model before widening Android support. | The app handles silence, background noise, wrong notes, repeated notes, and microphone interruptions without reporting confident results from ambiguous audio. |

Start with **single-note violin exercises** in first position, fixed tempo per take, 3/4 and 4/4, and simple note values and rests. Include repeated notes and a straightforward tie to test when the player should make a new attack. Start with bundled exercises, then add local import for the supported MusicXML subset. Double stops, accompaniment, complex repeats, expressive tempo following, and reading scanned PDFs can come later. MusicXML gives us the note pitches and durations needed to score a take. [W3C MusicXML timing and notation guide](https://www.w3.org/2021/06/musicxml40/tutorial/midi-compatible-part/)

## First emulator exercise

- Bundle the traditional melody **Twinkle, Twinkle, Little Star** in **A major**, in **4/4**, as a single violin part in MusicXML. Use all 12 measures, with four measures per line.
- Open the practice screen in landscape. Show two staff lines at a time so the player can read ahead. When playback reaches the second line, scroll it smoothly to the top while the third line slides in below. Keep the last two lines visible after the exercise ends. Give busier measures more room, and align the highlight with the displayed note, including sustained half notes.
- Start at **80 BPM** and allow tempo changes before each take. Play one audible bar of count-in with an accented first click and a visible count. Then highlight the active note against the selected tempo. Keep the exercise itself silent for this first playback test.
- Turn on **Record audio**, tap **Start**, and grant microphone permission. Save the performance as a mono 48 kHz, 16-bit PCM WAV in **Music → Practice with Victor** after stopping or finishing. The recorder warms up during the count-in and saves audio from the first playing beat. Leave **Record audio** off for a playthrough without saving.
- On the emulator, check landscape layout, the count-in audio, note highlighting, the line transition, and stopping and restarting. To test recording, open **Extended controls → Microphone** and turn on **Enable Host Microphone Access**, then play or speak near the computer’s mic after the count-in. Open the saved WAV in the emulator’s Files app and listen to it. Validate violin input and timing accuracy later on a real phone. [Android Emulator extended controls](https://developer.android.com/studio/run/emulator-extended-controls)
- Render this bundled exercise directly in Compose using its MusicXML system breaks. Revisit a general-purpose score renderer when adding support for imported scores.

## How scoring will work

- **Pitch.** Start with Android `AudioRecord` and a YIN-style pitch detector. Use the stable portion of each note for intonation and treat the bow attack and low-confidence frames separately. Use the selected A4 reference for both the tuner and score grading. Keep audio processing on-device. Save WAV files only when the player enables recording. [Android AudioRecord reference](https://developer.android.com/reference/android/media/AudioRecord)
- **Rhythm.** Use one monotonic clock for the count-in, expected note times, and microphone timestamps. Measure timing from the captured audio and account for device latency. Detect bow attacks separately from pitch changes so repeated notes can be scored. Start with **onset timing** and add duration grading after we can reliably detect note endings. [Android audio timestamp reference](https://developer.android.com/reference/android/media/AudioTimestamp)
- **Metronome.** Use the visual beat for the first scored tests. Test the audible click through headphones as a separate configuration. A click from the phone speaker can reach the microphone and be mistaken for an attack, so validate speaker-click scoring before enabling it.
- **Score rendering and iOS.** When expanding score support, evaluate OpenSheetMusicDisplay in an offline WebView and verify that its cursor can follow the same note positions used by the scorer. Keep the score timeline, tuning math, and scoring tests independent of Android audio and UI APIs so they can carry forward to iOS. Plan for macOS with Xcode when iOS work starts. [OpenSheetMusicDisplay](https://github.com/opensheetmusicdisplay/opensheetmusicdisplay), [Apple Xcode system requirements](https://developer.apple.com/xcode/system-requirements/)

## Set up the Android development environment

1. **Install the Ubuntu 24.04 prerequisites.** Android Studio’s Linux guide lists several 32-bit libraries. Ubuntu 24.04 provides `libncurses6:i386`, while the guide names the legacy `libncurses5:i386` package from Ubuntu 22.04. [Android Studio Linux installation guide](https://developer.android.com/studio/install), [Ubuntu ncurses package index](https://packages.ubuntu.com/libncurses)

   **If i386 isn’t enabled on your x86-64 machine**, run `dpkg --print-architecture` to confirm it reports `amd64`, then run `dpkg --print-foreign-architectures`. If the second command doesn’t list `i386`, enable it and refresh APT’s package lists.

   ```bash
   sudo dpkg --add-architecture i386
   sudo apt update
   ```

   **If APT skips Mozilla’s `binary-i386/Packages` index**, you can continue if `sudo apt update` otherwise succeeds. To suppress the notice on an `amd64` machine, open `/etc/apt/sources.list.d/mozilla.list` with `sudoedit` and add `arch=amd64` inside the existing brackets on Mozilla’s `deb` line. Preserve the existing `signed-by` setting.

   ```text
   deb [arch=amd64 signed-by=/etc/apt/keyrings/packages.mozilla.org.asc] https://packages.mozilla.org/apt mozilla main
   ```

   For a `mozilla.sources` file, use `Architectures: amd64` in the Mozilla stanza. Apply the filter only to Mozilla’s entry, keep `i386` enabled for the Ubuntu repositories, and rerun `sudo apt update`. [Mozilla’s APT setup](https://support.mozilla.org/en-US/kb/install-firefox-linux), [Ubuntu APT source options](https://manpages.ubuntu.com/manpages/noble/man5/sources.list.5.html)

   After a successful `sudo apt update`, confirm APT can see the 32-bit packages. If a package has no version under `Candidate`, use the troubleshooting step below.

   ```bash
   apt-cache policy libc6:i386 libncurses6:i386 libstdc++6:i386 libbz2-1.0:i386
   ```

   Install the prerequisites once the candidates are available.

   ```bash
   sudo apt install libc6:i386 libncurses6:i386 libstdc++6:i386 lib32z1 libbz2-1.0:i386
   ```

   **If APT still can’t find the packages**, check whether the official Ubuntu entries in `/etc/apt/sources.list.d/ubuntu.sources` limit downloads with `Architectures: amd64`. If so, include `i386` in that field on the official entries and rerun `sudo apt update`. On an upgraded system, also check `/etc/apt/sources.list` for an `[arch=amd64]` filter. [Ubuntu 24.04 APT source layout](https://documentation.ubuntu.com/release-notes/24.04/#deb822-sources-management), [APT source options](https://manpages.ubuntu.com/manpages/noble/man5/sources.list.5.html)

   If a tool specifically reports that `libncurses.so.5` is missing, identify and update that tool. Ubuntu 24.04’s `libncurses6:i386` supplies `libncurses.so.6`, which cannot satisfy that legacy dependency. [Ubuntu 24.04 ncurses file list](https://packages.ubuntu.com/noble/i386/libncurses6/filelist)

2. **Install stable Android Studio.** Download the Linux package, extract it into a directory you own, such as `~/apps`, and launch `~/apps/android-studio/bin/studio`. Complete the Setup Wizard and note the Android SDK location it displays. [Android Studio download](https://developer.android.com/studio), [Linux installation guide](https://developer.android.com/studio/install)
3. **Install SDK components.** In **Tools → SDK Manager**, install the latest stable SDK platform compatible with the project template. Under **SDK Tools**, install **Android SDK Platform-Tools**, **Android SDK Build-Tools**, and **Android SDK Command-line Tools (latest)**. The emulator is optional for layout testing. Use a physical device to validate violin input and timing. [Android SDK Manager](https://developer.android.com/studio/intro/update#sdk-manager)
4. **Set up the terminal.** Add the following to `~/.bashrc`, replacing the SDK path if Studio chose a different location. Open a new terminal or run `source ~/.bashrc`, then run `adb version` to verify access. [Android SDK environment variables](https://developer.android.com/tools/variables)

   ```bash
   export ANDROID_HOME="$HOME/Android/Sdk"
   export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
   ```

5. **Create the project when implementation starts.** In Android Studio choose **New Project → Empty Activity** and use the Kotlin/Compose template. Use **Android 11 / API 30** as the proposed minimum for the first pass, provided your test phone supports it. Use the generated Gradle wrapper and the template’s Gradle JDK configuration. If terminal builds pick a different JDK, point `JAVA_HOME` to the compatible JDK selected in Android Studio. [Create an Android project](https://developer.android.com/studio/projects/create-project), [Gradle JDK configuration](https://developer.android.com/build/jdks)
6. **Verify the build.** After Gradle sync completes, run this from the project root. The debug APK should appear under `app/build/outputs/apk/debug/`.

   ```bash
   ./gradlew assembleDebug
   ```

## Set up the physical Android test device

1. **Enable Developer options.** On the phone, open **Settings → About phone** and tap **Build number** seven times. On some phones, **Build number** is under **Software information**. Open **Developer options** and turn on **USB debugging**. [Android developer options](https://developer.android.com/studio/debug/dev-options)
2. **Set up USB access on Ubuntu.** Install the Android USB device rules, then use `id -nG` to check that your user belongs to `plugdev`. If `plugdev` is missing, run the group command below and sign out and back in so the new membership takes effect. [Android hardware device setup](https://developer.android.com/studio/run/device)

   ```bash
   sudo apt update
   sudo apt install android-sdk-platform-tools-common
   id -nG
   # Run only if plugdev is missing from the list
   sudo usermod -aG plugdev "$(id -un)"
   ```

3. **Connect and authorize the phone.** Unlock it and plug it in with a USB data cable. Accept the **Allow USB debugging?** prompt on the phone. Run `adb devices -l`. Your phone should show up with the status `device`. If it shows `unauthorized`, unlock the phone and check for the prompt. If it’s absent, try another data cable or port and use **Tools → Troubleshoot Device Connections** in Android Studio. [Troubleshoot device connections](https://developer.android.com/studio/run/device#troubleshooting)
4. **Deploy the app.** Select the phone in Android Studio’s device menu and click **Run**. Once the microphone test screen exists, start a session and grant microphone access **while using the app**. Check that playing a sustained note moves the input meter and that stopping the session releases the microphone. Also try denying permission and verify that the screen tells you how to proceed. [Android runtime permissions](https://developer.android.com/training/permissions/requesting)
5. **Establish a repeatable test setup.** Start in a quiet room using the phone’s built-in mic with Bluetooth disconnected. Keep the phone position consistent. Use a separate tone source to test 440 Hz and 442 Hz, play the four open strings, then try a short exercise with one deliberately flat note, one late note, and one skipped note. Record the phone model, Android version, tempo, and audio route with each test so timing differences can be reproduced.

The first hardware checkpoint is a debug build on a physical phone that can hear a bowed open string and give a stable pitch reading against both 440 Hz and 442 Hz. Use that microphone data to guide rhythm scoring and the choice of exercises.
