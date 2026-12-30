# MyCareer Creator for Android

An unofficial offline utility for NBA 2K14 **PC-format** roster and MyCareer files, intended for Windows and compatible Android Windows environments (e.g. Winlator). Android 8.0+. No root, internet, analytics or broad storage permissions required. This is not a port of NBA 2K14; no game files, cyberfaces, roster files or animation assets are distributed.

## Download — v1.0.2

[Download MyCareer Creator v1.0.2 (signed Android APK)](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/main/downloads/MyCareer_Creator_v1.0.2.apk)

This update uses the existing release signing identity. Keep your original roster and career files backed up.

## Important: one-time save setup (v1.0.2)

This is an instructions-only compatibility hotfix. The tested v1.0.1 save-generation and SLAM installation logic is unchanged. Shai Gilgeous-Alexander initially lost progression when relying on autosave alone. After saving under a new filename in the game, autosave worked. A subsequent Michael Porter Jr. test confirmed that Save As **before playing the first game**, then exiting and reloading the new save, was sufficient for the game to retain progression via autosave.

This is a tested workaround, not an engine-level fix or a guarantee for every roster/device. After generation the app reminds you to perform this step. Keep the original template and generated save until the new career's record, stats and next opponent survive a reload.

## What's included

- Reusable career template from one completed regular-season NBA game. Use the same template for different eligible players on the same compatible roster, including players on other teams.
- Preserves career progress and normal coach/role decisions; no starter override.
- Optional SLAM SigExt and GotoShotExt support; installs matching INIs directly into an accessible game directory.
- Winlator-friendly export: only transfer the CMG manually when Android cannot access the Windows Saves folder.
- Vanilla / custom roster support, with SLAM optional.
- Short surname filenames, collision avoidance for directly installed files, and optional ZIP installer.
- Updated instructions and compatibility checks.

## How to use

1. Load your desired roster in NBA 2K14 PC, save the roster (.ROS), start a disposable MyCareer with that roster, get drafted, complete at least one regular NBA game, save and reload. Keep the original CMG as your template. It can be reused across teams for compatible players; a different roster may require a new template.
2. For Winlator, use the container's Windows file manager to copy the ROS and template CMG to Downloads or another shared folder Android can access.
3. Import the ROS and CMG into MyCareer Creator. Choose an eligible player.
4. For vanilla, leave SLAM off and export the CMG. For SLAM, choose the game folder containing nba2k14.exe, enable SLAM and tap Find matching INIs. Alternatively import one or both matching roster INIs yourself. Tap **Install animations + export CMG** and export to an accessible location. Matching INIs are installed into the selected game folder. SLAM and compatible animation mods must already be installed.
5. Close the game. Copy the exported CMG into the Windows container's exact `%APPDATA%\2K Sports\NBA 2K14\Saves` folder, using its Windows file manager. Keep the exact filename; do not overwrite another career. If Android exposes the real Saves folder, full direct installation is optional. When direct installation isn't possible, use the ZIP fallback and its included instructions.
6. Open the game and load the newly generated career. **Before playing the first game**, use the game's Save As option to create a new, unused career name. Exit MyCareer and reload the new file. You should not need to make a new file after every game. Let the next game autosave, exit and reload to verify that stats, record and opponent have updated.
7. Optional SLAM: if animations do not carry over to the new filename, close NBA 2K14 and make a copy of the generated career-specific INI in each installed SLAM roster directory, named to match the new CMG (e.g. `Edwards2.CMG.ini`). Keep the old INIs, do not overwrite any unrelated file, and ensure SLAM itself is loaded at launch. Standard mode has no INI requirement.

The app does not reset existing draft or season progress, create missing cyberface/animation assets, or guarantee compatibility with every roster. The created MyPlayer may remain in the league. The game can initially display the original MyPlayer portrait and refresh it after a game; occasional identity/portrait mismatches have occurred. In a supplied Porter Jr. comparison, NBA 2K14 rewrote stored first/last-name strings shared by multiple players during Save As; this remains unresolved. Keep disposable templates and backups; the underlying saves engine is unchanged in this hotfix. Normal MyCareer coach decisions determine your starting role.

## Verification

- Owner-tested QOL2K conversions: Cooper Flagg, Victor Wembanyama and Anthony Edwards. Career/record/next-game progression and animation persistence verified in-game after save and reload. RC3 hybrid installation confirmed on Odin 3; Edwards' post-game portrait and interview showed the correct player.
- Owner-tested vanilla roster import and Carmelo Anthony conversion/control without SLAM. Extended vanilla save/reload and season progression still need community testing.
- Automated fixture tests: original inputs unchanged, byte-identical known-good career conversion, all 744 signature and 89 go-to shot assignments preserved, generic key validation, matching filenames, standard and ZIP export, progress and checksum checks. Actual behavior may differ on other devices or roster combinations.
- Additional owner tests: Shai and Porter Jr. autosave worked after in-game Save As. The Porter pregame save had the same progression field as the original; the postgame autosaved file advanced that field. Exact cause of initial autosave failure remains unknown.
- Signed APK with the same certificate as v1.0.0.

Please report device model, Android version, Windows container/version, roster, whether SLAM is enabled, and the issue. Don't post private saves unless you intend to share them.

## Build and signing

Native Android Java, no runtime dependencies. Open in Android Studio with JDK 17+, Android API 35 and AGP 8.7.3-compatible Gradle. Or use the manual build script:

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export CAREER_KEYSTORE=/private/path/release.p12
export CAREER_PASSWORD_FILE=/private/path/signing-password.txt
./scripts/build-release.sh
```

App ID: `com.cpfilmz.careercreator`. Min SDK 26, target SDK 34. The output is `build/manual/MyCareer_Creator.apk`. Keep the original signing key private and increase versionCode with every update. Tests require privately supplied fixture files; none are distributed. See TEST_RESULTS.txt.
