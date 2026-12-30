# MyCareer Creator for Android

An unofficial, offline utility for NBA 2K14 **PC-format** roster and MyCareer files, intended for users running the PC game on Windows or in a compatible Android Windows environment. Android 8.0+; no root, internet, analytics, or broad storage permissions. This is not an Android port of the game. No game data, rosters, cyberfaces, models, logos, or other game assets are distributed.

## Download

Download the signed **[MyCareer_Creator_v1.0.0.apk](https://github.com/Aihoward/MyCareer-Creator/releases/download/v1.0.0/MyCareer_Creator_v1.0.0.apk)** from [GitHub Releases](https://github.com/Aihoward/MyCareer-Creator/releases). Android may ask you to allow your file manager to install APKs. Keep your original roster and career files backed up.

## v1.0.0 — Stable release
The first stable release uses a red-and-charcoal design, a new original NBA 2K14 compatibility header, and the same save engine as the owner-tested beta.2. It installs as an update to beta.2 using the same signing identity.

The app includes a visible **How to use** button with seven setup steps and troubleshooting.

1. Install the signed APK on Android using your usual file manager.
2. In NBA 2K14 PC, load your custom roster. Create a new disposable MyCareer using that roster; advance until drafted to an NBA team, and save a .CMG.
3. In MyCareer Creator, choose the .ROS and matching .CMG using the Android file picker.
4. Search for a player, or filter by active NBA team. Select their name. The screen shows their actual team and existing cyberface ID from the imported roster.
5. Generate and confirm; export to a new file in a folder you can access (Downloads is suitable).
6. Copy the exported .CMG into the game's Saves folder in your Windows environment. Keep your original saves. Load, play, save, and reload.

The fresh template must belong to the same league roster and contain the desired player on their same current NBA team. Players not on an unambiguous current NBA team or with duplicate matching identity are not supported. The app rejects incompatible formats and invalid checksums. It modifies only the two empirically identified player/team selector fields and recalculates CRC32; it does **not** regenerate draft history, career progression, stats, contracts, team membership, or install cyberface assets. Use a disposable template. Do not assume that creating a new CMG from an old/different roster is possible. There is no guarantee that every modded roster or game version works.

## Build and signing

- Native Android Java application; no runtime dependencies.
- Open this directory in Android Studio with JDK 17+ and Android API 35 installed, using Gradle compatible with AGP 8.7.3. Sync/build, or run the manual Linux build script.
- The signed public release was built with official Android Build-Tools 35.0.0 and API 35, Java 8 bytecode via ECJ, D8, AAPT2, zipalign and apksigner.
- App ID: `com.cpfilmz.careercreator`. Min SDK 26; target SDK 34.
- Increase versionCode on every update. Keep the existing package name and the original private release keystore; do not distribute the keystore or password.
- The account owner has a **separate private signing backup**. With a valid local SDK and key backup unpacked privately, run:

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export CAREER_KEYSTORE=/private/path/release.p12
export CAREER_PASSWORD_FILE=/private/path/signing-password.txt
./scripts/build-release.sh
```

The APK is placed in build/manual/MyCareer_Creator.apk. Android Studio users can also build an unsigned release and sign with the same key. Keep the key out of Git, release ZIPs, and community posts.

## Verification

The original game fixtures remain private and are not included. The test runner expects these user-supplied files in a fixture folder: QOL2K.ROS, MyCAREERtest.CMG, IRVING.CMG, DURANT.CMG, plus a separate confirmed Anthony_Edwards_TEST.CMG.

```bash
./scripts/test-engine.sh /path/to/private-fixtures /path/to/Anthony_Edwards_TEST.CMG
```

Verified in the JVM against the supplied roster: 1,665 slots, 520/521 unique current-roster player/team identity matches in the fresh MyCareer, 519 eligible unique selection candidates. Five tested output files were parsed back correctly for Edwards, Flagg, Wembanyama, Irving, and Durant. The Android Java engine generated **exactly the same bytes** as the Edwards save the owner had tested successfully in NBA 2K14. Wrong file type, invalid checksum, and mismatched 2014 saves were rejected. APK v2/v3 signing and zip alignment verified. The owner reported beta.2 working on real hardware. The v1.0.0 visual changes have not yet been independently tested on a physical Android device; additional generated player outputs have not been individually confirmed in-game.

## Community compatibility checklist

- Install and open on Odin 3 and another Android device.
- Import valid files from internal storage and an SD card.
- Generate Anthony Edwards, load and play, save and reload.
- Repeat with at least two other players and teams.
- Try mismatched template and invalid file; app should reject them.
- Cancel import/export; verify original file bytes/size remain unchanged.
- Test touch, controller navigation, landscape and portrait.
- If a picker/provider won't allow exporting directly into the game's folder, save to Downloads then move/copy the file using the normal file manager.
- Report app version, device model/Android version, roster version, whether the app rejected the file, and whether the generated career loaded. Don't publicly share private saves unless you intend to.
