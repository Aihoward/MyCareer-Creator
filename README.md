# MyCareer Creator for Android

An unofficial offline utility for NBA 2K14 **PC-format** roster and MyCareer files, intended for Windows and compatible Android Windows environments (e.g. Winlator). Android 8.0+. No root, internet, analytics or broad storage permissions required. This is not a port of NBA 2K14; no game files, cyberfaces, roster files or animation assets are distributed.

## v2.2.1 — Stable cyberface inspector hotfix (January 1, 2027)

[Download MyCareer Creator v2.2.1 (signed APK)](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/main/downloads/MyCareer_Creator_v2.2.1.apk)

Version code 32. Promoted from the owner-tested RC2 with only version labels and release documentation changed. Fixes the original PC IFF front-stream-directory layout that could report “Invalid IFF stream bounds” or display scrambled colors. The decoder now reconstructs the logical texture data using validated original chunk offsets with support for both tested PC and older RED MC layouts. Owner confirmed the RC2 Android visual test passed. No changes to MyCareer generation, editor, SLAM, name matching or installation behavior. Unknown IFF layouts may still be unsupported.

Install over your existing version to keep your saved identities, settings and undo backups; do not uninstall or clear app data. Original IFF files remain unchanged.

## v2.2.1 RC2 — Cyberface texture layout hotfix (historical)

[Download signed v2.2.1 RC2 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.2/downloads/MyCareer_Creator_v2.2.1-rc.2.apk)

RC1 opened the original PC IFF containers, but certain textures appeared scrambled because their compressed stream stored chunks in priority/mip order rather than logical resource order. RC2 reconstructs the logical texture stream using its original chunk directory, with strict range, overlap, and size validation. The two reported files render with normal skin and hair in a desktop GLES2 preview using the app shaders. Older IFF layouts remain supported. No source IFF is modified. Regression tests check exact decoded pixel values and malformed chunk directories. The owner subsequently confirmed the Android visual test passed; superseded by stable v2.2.1.

## v2.2.1 RC1 — Cyberface inspector compatibility hotfix (historical)

[Download signed v2.2.1 RC1 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.2/downloads/MyCareer_Creator_v2.2.1-rc.1.apk)

Version code 30. Adds support for the validated PC IFF front-stream-directory layout with auxiliary records before the resource table. The observed data stream can declare 16 bytes beyond the actual compressed payload size; the decoder recognizes only the observed layout and exact permitted length difference, with strict stream bounds and zlib/checksum validation. Both owner-supplied files that previously failed with “Invalid IFF stream bounds” now decode five textures, validated 3D geometry, 13 draw parts, original BC3 skin color and BGRA8 hair with alpha. All three previous sample formats remain supported. No assets or file identities are embedded in the APK.

RC1 was superseded by RC2 after the owner reported scrambled textures on the original two IFFs. No career, editor, SLAM, face matching or installation changes. Unknown IFF layouts may still be unsupported; preview rendering and native game appearance are distinct.

## v2.2.0 — Previous stable release (December 31, 2026)

[Download MyCareer Creator v2.2.0 (signed APK)](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/main/downloads/MyCareer_Creator_v2.2.0.apk)

Version code 29. Promoted directly from the owner-tested 2.2 RC2 feature set, with only version labels and release documentation changed. Install over the existing app to retain its app data and remembered identities; the package and release signing certificate are unchanged. Do not uninstall or clear app data if you need saved face identities or private undo backups.

**MyCareer:** create careers from compatible PC-format vanilla or custom rosters, reuse a completed-game template, select players, batch export CMGs, optional SLAM animation sidecars, edit supported ratings/tendencies/jersey/overall, and preserve backups. After creating a new career, follow the in-app one-time Save As instructions before playing. Android cannot necessarily write to Windows-container save folders; export and transfer the CMG when required.

**FaceScan Auto Sync:** choose a roster and up to five ZIP/extracted packs, scan names and exact-file identities, search any roster player, inspect supported IFFs in interactive 3D color, review matched sources, install missing faces, or use explicit reversible tests/replacements. Deep Scan, duplicate/conflict detection, saved identities, community map import/export and combined coverage reports are supported. Each pack retains independent source IDs; review and install from one active source at a time. Unresolved matches remain unresolved rather than guessed. No asset deletion or roster editing during face sync.

**Limitations:** Anonymous never-identified IFFs may need manual identification; a missing match does not prove absence. Archive formats other than ZIP and nested archives require extraction/repacking. Face and body/tattoo compatibility is not automatically repaired. No actual game/face/roster files are distributed. Owner reported the 2.2 RC2 final checklist passed; no new gameplay changes or gameplay retest required.

## v2.2 RC2 — Final stabilization candidate (historical)

[Download signed v2.2 RC2 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.2/downloads/MyCareer_Creator_v2.2.0-rc.2.apk)

Version code 28; owner reported the final device checklist passed; superseded by stable 2.2.0. The owner confirmed RC1 found no usable match for Ryan Nembhard in the available pack. No claim that an unidentified file is definitely absent.

- **Scan settings:** Deep file scan is always visible and remembered; every ZIP is checksum-indexed regardless of the folder setting. Folder scans read original files, not extracted copies. Exact saved ZIP directory validation is still required to reuse an index.
- **Multiple packs:** Choose the first ZIP or extracted folder, then use **Add another ZIP pack** or **Add another extracted folder** for up to five sources. The first Choose buttons replace the current list; **Manage / switch packs** selects an individual review source or removes a list entry without deleting files. The app remembers source permissions where Android grants persistent access. Tap **Scan roster + all packs**, then **Search all indexed packs**. Each pack is indexed independently, so identical numeric IDs/path names from different packs do not mix. Review and install from one active pack at a time using the existing protected single/batch workflow. Scan failures are reported individually and coverage is labeled incomplete. Combined inventory is bounded to 80,000 entries.
- **Duplicate detection and identity memory:** exact SHA-256 copies across sources inherit explicit name claims; conflicting claims for the same bytes block automatic identification, and community identities still require review. Identical extra copies and their size are reported, but no pack or installed files are deleted. The app does not infer identity from duplicate numeric IDs. Formerly confirmed names remain in app data; optional text-only identity import/export is unchanged.
- **Coverage reports:** Export all-pack coverage for per-player results across the scanned sources; the detailed active-pack report and unresolved list remain separate. Unidentified, same-ID, inferred, community and explicitly named/remembered matches are distinguishable in the source details. No report contains face or roster bytes.

The signing certificate, package, career generator/editor, 3D inspector, undo, optional SLAM and native save handling remain unchanged. All desktop tests passed; the owner subsequently reported the final device checklist passed. No career gameplay test required. RAR/7z/nested archives still need extraction or repacking, unlabelled new IFFs still require identification, and face/body/tattoo compatibility is not automatically repaired.

## v2.2 RC1 — Roster-to-pack name reconciliation

[Download signed v2.2 RC1 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.2/downloads/MyCareer_Creator_v2.2.0-rc.1.apk)

Version code 27; historical development candidate. Select ROS and a ZIP or extracted pack, then **Scan roster + face pack**. Game folder is optional for read-only availability; select it and scan again before installing. **Find player by name / pack availability** searches the entire roster, including already-installed players and the names outside the active installation scope. Details distinguish named matches, inferred/same-ID candidates, conflicts, checksum matches and unresolved names. Review or inspect matching files directly; existing faces remain protected by the normal install workflow.

Name matching now handles exact full names with filename punctuation, accents, benign quality/CF/version tags, and explicit last-name/first-name comma order. It also connects named preview images carrying an explicit png ID to that ID only in the same pack group. It does not pair unlabeled images/files by order. Exact previously confirmed file SHA-256 identities are considered during scan rather than only after opening the viewer. Byte-identical duplicates inherit the complete set of supported claims and do not require re-identification; conflicts block automatic installs. Different content variants remain distinct. Folder **Deep file scan** reads IFF bytes in place (default on; optional for quick name-only scans), while ZIP indexes already include digests. The original cache validation and per-file install SHA verification are retained. Deep scans can take time for multi-gigabyte packs. No assets extracted or modified during scan.

**Export my confirmed identities** produces a small text file of local checksum/name pairs, not cyberfaces or roster data. **Import community identity map** accepts that format; imported claims stay separate, conflicting imports are refused, and exact-file community matches require explicit review/selection. Deliberate replacement/test assignments are not learned. Full 3D inspection, queue, missing-only installs, backups and guarded undo remain available. This does not identify an anonymous, never-before-seen IFF without name evidence or a confirmed checksum. It cannot guarantee the 15 unresolved players are supplied in the selected pack, or fix cross-player body/skin/tattoo settings.

All desktop regressions passed, including name/preview-ID matching, missing-only protection, conflict rejection, local/remote SHA matching, duplicate handling, and coverage for an already-installed player. All 15 names from the owner's real missing-player report matched synthetic differently numbered sources in an offline test; actual ARD2K face availability was not verified. No private fixtures distributed. Device UI/deep-read/import-export smoke check pending. Career, editor, SLAM and save engine code unchanged.

## v2.1.0 — Stable release

[Download MyCareer Creator v2.1.0 (signed APK)](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/main/downloads/MyCareer_Creator_v2.1.0.apk)

Version code 26. Promoted from owner-tested RC4: the owner confirmed the combined Odin 3 checklist passed and exported a QOL2K report with 15 unresolved players. Same feature code, same release certificate; only version labels updated. Missing faces, explicit reversible tests/replacements, accurate name evidence where available, full-color inspector, queue, saved ZIP index and history remain as described below. Unknown/anonymous IFFs are not automatically identified. Cross-player appearance differences are not repaired by roster edits. No gameplay retest required for this promotion.

## v2.1 RC4 — Faster face review, reversible installs

[Download signed v2.1 RC4 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.1/downloads/MyCareer_Creator_v2.1.0-rc.4.apk)

Version code 25. The 3D inspector hides the separate forehead accessory overlay by default to remove the false headband; an optional switch reveals it. Original skin/hair and the three supported IFF layouts remain unchanged, with gently adjusted lighting. Shared eye, mouth and accessory shaders are still approximations. From a scanned pack, use **Previous / Next** to browse the current filtered results (SD variants first). Unreadable variants can be skipped. **Hide known installed players** keeps unidentified files visible while filtering named installed players. Extracted folders are best for fast preview navigation; ZIP selections still stream to the requested entry.

**Match by name** keeps the missing-only policy. The app remembers confirmed names against the exact inspected SHA-256, not a numeric ID; matching files show the remembered name on future inspection, with an option to forget it. Use **Add to queue** to stage up to 20 inspected missing faces (256 MiB maximum, temporary app-cache files); review and install together, or remove entries. The queue lasts for the current screen session, not a process restart. Existing automatic batch matching remains missing-only. **Replace / test** is a separate, deliberate single-face workflow allowing any unambiguous eligible roster slot, including existing IFFs. Tests and replacements never teach an identity. Original replacement bytes are verified and stored in private app history before an overwrite; all RC4 installs have individual undo receipts. **Face installation history / undo** removes a newly installed file or restores an original only if the expected state matches; edits outside the app are refused. Export the original backup if necessary, especially before clearing app data or uninstalling. The game must be closed. Interrupted writes with unknown destination bytes require manual recovery from the exported original. No original game, roster, or animation data is distributed.

The last selected pack is remembered if Android grants persistent access. Saved ZIP indexes contain metadata and per-IFF hashes only. A fresh central-directory comparison must agree before reuse; install/inspect still verify selected IFF bytes. **Force full ZIP rescan** is available. Extracted folders are indexed again without reading known-size IFF bodies. **Export missing players list (.txt)** lists unresolved roster players, actual teams and target IDs; these are unresolved in this pack, not proof that a face does not exist.

Owner confirmed RC3 full-color previews for four additional faces and a deliberate cross-player test loaded in game. Different player body/head/skin/accessory settings can produce distorted faces or misplaced tattoos; RC4 does not attempt to change the roster or guarantee native visual fidelity. No career, SLAM or save engine changes. Desktop fixture, rendering, history and cached-index tests passed; real Android provider and UI smoke tests remain pending.

## v2.1 RC3 — Automatic full-color IFF compatibility

[Download signed v2.1 RC3 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.1/downloads/MyCareer_Creator_v2.1.0-rc.3.apk)

Version code 24. **3D color preview** now opens automatically for three validated PC IFF layouts, including HD and SD meshes, DXT1/DXT5 and uncompressed BGRA8 color textures, and models stored after texture resources in either compressed stream. The viewer reads resource-relative pointers and identifies the original face/hair layers using their shared internal material-role identifiers rather than guessing skin tone or treating normal maps as color. It retains rotation, zoom, neutral shared-material approximations and read-only inspection. If a layout is still unrecognized, the app shows geometry or flat textures rather than guessing full color. This is not visual player recognition; match only the player you recognize. All three private samples rendered in front and angled views using the app's shaders with zero GLES errors; full toolkit tests passed, no user assets changed or distributed. Android device verification remains pending for RC3. No change to career generation, animation installation or game saves.

## v2.1 RC2 — Improved cyberface color preview

[Download signed v2.1 RC2 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.1/downloads/MyCareer_Creator_v2.1.0-rc.2.apk)

Version code 23. The inspector now reads validated per-material draw ranges, decodes the original BC3 hair transparency, separates the skin and hair color layers, and uses the actual vertex normals for lighting. **3D color preview** is the default for the supported seven-material layout; it is a preview, not the NBA 2K14 game shader. Eyes and mouth use neutral approximations when shared textures are unavailable. Single-layer and flat modes suggest a likely color texture instead of blindly choosing the last texture; normal maps and grayscale masks are rejected by the suggestion heuristic where distinguishable. This is not automatic player identification. Other IFF mesh layouts may still show only flat textures. The original sample was rendered from multiple angles with the app shaders on desktop OpenGL ES 2.0; RC2 Android device verification and other IFF variants remain outstanding. The original RC1 geometry and touch viewer were confirmed on Odin 3.

## v2.1 RC1 — 3D Cyberface Inspector (experimental)

[Download signed v2.1 RC1 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.1/downloads/MyCareer_Creator_v2.1.0-rc.1.apk)

Version code 22. Open **FaceScan Auto Sync → Inspect a single cyberface (.IFF)** to decode one file without scanning a pack. Or scan a ZIP/extracted pack once, choose **Browse pack player IDs**, select a source ID, and tap **Inspect 3D face**. Select the exact SD/HD variant if prompted. ZIP preview reads the selected entry without extracting the entire archive; sequential access may take time for large packs.

The viewer reconstructs supported original PC IFF geometry locally. Drag to rotate, pinch to zoom, reset the view, switch between untextured geometry, experimental single-layer texture, and flat original textures. Hair, eyes and other materials may look incorrect in single-layer mode. Some IFF formats may only support texture inspection or may not decode yet. No automatic face recognition or identity guessing.

With a roster and game folder selected, tap **Match player by name**. Identify the correct missing player, check the roster team and target ID, then confirm **Install this face**. Only the exact inspected bytes are copied and SHA-256 verified; the roster and existing faces stay unchanged. Pack identity conflicts and ambiguous target slots remain blocked. The active-NBA filter remains available. No game or career run needed to inspect a face.

Validated on one privately supplied PC IFF: five texture resources, 38,954 vertices, 39,892 validated triangles. Android touch/OpenGL behavior and support for other IFF variants require device testing. No private game assets included. All existing toolkit tests passed.

## v2.0 RC6 — Search the entire pack by player name or cyberface ID

[Download signed v2.0 RC6 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.0/downloads/MyCareer_Creator_v2.0.0-rc.6.apk)

Version code 21, original package and signing certificate. Select the roster, source ZIP/folder and game folder and scan once. **Browse pack player IDs** lists all numeric source IDs (grouping SD/HD/platform variants), unnumbered entries, and any player-named previews that could not be linked to a unique source ID. Search by name, exact source ID or exact target ID. The index distinguishes explicit filename/map names, inferred preview and ID-pattern links, conflicts, unidentified IDs and unusable files. The additional one-to-one elimination rule can infer a name only in a complete folder with at least five other linked names/IDs and exactly one unmatched name and file; it never pairs multiple unknowns by order. Inferred links require review and are not visual verification.

Tap a named match to see its target roster name, team, destination ID, source variants, and installed-file status. **Install this face** copies an eligible missing match using its target ID after confirmation; also available from Find player by name after a scan. Unidentified, conflicting and same-number-only entries cannot be installed directly from the new index. Existing batch and manual review workflows remain available. After installation the catalog is retained and target filenames refreshed where possible, so additional search does not require rereading the ZIP during the same session. Reports include a pack player index section.

Private owner-supplied ARD2K inventory replay: 483 unique IDs, 458 linked to a single name by explicit or inferred evidence, 25 unidentified/conflicting IDs, 25 named previews without a unique ID. All 13 previous inferred missing conversions remain identical. Ryan Nembhard has no identified name or matching source ID; Andrew Nembhard is indexed separately. Actual unknown IFF files may contain unidentifiable players, so the app does not claim to recognize them visually. No game data distributed. Existing career, SLAM and backup features are unchanged.

## v2.0 RC5 — Player-name lookup and active NBA filter

[Download signed v2.0 RC5 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.0/downloads/MyCareer_Creator_v2.0.0-rc.5.apk)

Version code 20, original package and signing certificate. **Active NBA players only** is enabled by default; the selected target roster must assign a player to exactly one current NBA team for automatic installation. Turn the filter off to intentionally include other named slots (prospects, free agents or historic players). IDs and name evidence remain independent of the donor pack's team folders.

After selecting the roster, tap **Find player by name**. Search all named roster entries regardless of the installation filter, using a full or partial player name (accent-insensitive). Tap a result for its actual target-roster team, face ID, installed-file status, scope and matching evidence if a pack was scanned. If the game directory is selected, the lookup checks filenames directly without reading the source ZIP. A file-present result is not visual verification. Review and installation details label the actual roster team separately from the donor path. Long installation details can be opened on demand.

Private report replay confirms that only one of the prior 13 inferred conversions belonged to an active QOL2K NBA team. The other 12 remain excluded unless users opt into all named players. Simulated post-install status leaves 15 active players unresolved in that pack. Existing installations are never removed or overwritten. No changes to MyCareer generation, editing, SLAM or backup engines. Android search dialog and actual face appearances remain device checks.

## v2.0 RC4 — Automatic cross-roster ID conversion

[Download signed v2.0 RC4 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.0/downloads/MyCareer_Creator_v2.0.0-rc.4.apk)

Version code 19, original package and signing certificate. On FaceScan Auto Sync, choose the target roster, ZIP (or extracted face folder) and game directory, then scan. The app automatically proposes cross-roster ID conversions from actual named preview image paths, complete preview/file groups, same-name/same-number anchors and a strongly supported ID shift learned across independent folders. It prefers a unique PC SD variant in the preview's folder rather than mixing platform-specific packs. No hardcoded roster or pack ID offsets or external roster required. Current team changes do not invalidate named-preview evidence. Unrelated or incomplete groups, conflicting explicit identities and uncertain shifts do not form automatic matches.

Tap **Review automatic ID conversions**, choose **Include all** (or use the include switch), then install the missing faces as one batch. The original files and roster are protected: the app copies each selected asset with the target ID and verifies it, never overwriting existing IFFs. Inferred matches are labeled and require explicit batch approval; the app does not recognize IFF faces visually or establish an exact name/ID relation from anonymous files alone. Reports distinguish explicit matches from inferred matches. RC3's ZIP inventory and report remain available.

Private owner-supplied archive inventory replay: 13 inferred SD conversions, 64,110,969 bytes, 144 unresolved, 1,082 already present. The identified shift is supported by 51 names across 28 folders in that inventory. This does not establish visual correctness or identify players absent from the pack's named previews. The actual archive bytes and Android installation are not tested here. Career generation, editing, batch, SLAM, backups and stable releases are unchanged.

## v2.0 RC3 — FaceScan read-only diagnostics

[Download signed v2.0 RC3 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.0/downloads/MyCareer_Creator_v2.0.0-rc.3.apk)

Version code 18, same package/signing identity. Scan the selected roster, game folder and face pack as before, then tap **Export scan report (.txt)**, even if there are zero matches. Save the text report to Downloads. It lists every streamed entry (including metadata, nested archives and ignored files), source IDs and byte sizes, roster player names and target IDs, installed IDs, unresolved/skipped players, and matching evidence. A separate bounded ZIP/ZIP64 central-directory listing checks whether the stream missed files when Android exposes a seekable file descriptor. If a mismatch is detected, installation is blocked. Non-seekable providers still get the streamed inventory with the limitation explicitly reported. No actual game data is included, and exporting does not modify the game, roster or pack. Review the report before sharing it.

This diagnostic does not identify anonymous faces by appearance, invent ID mappings or add RAR/7z extraction. The real ARD2K pack is not available in the build workspace. No changes to career generation, editing, batch, SLAM or backups. No gameplay test is needed.

## v2.0 RC2 — FaceScan Auto Sync without a second roster

[Download signed v2.0 RC2 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.0/downloads/MyCareer_Creator_v2.0.0-rc.2.apk)

Version code 17, same package and release certificate. RC2 changes only the FaceScan workflow and its guide; the proven MyCareer generation, editing, batch, SLAM, and backup engines are unchanged. The stable branch is unaffected.

1. **Select your roster (.ROS)**, a **ZIP face pack or extracted folder**, and the writable NBA 2K14 game folder. There is no separate donor-roster selector.
2. Scan. The app checks the expected target face filenames and indexes user-supplied pack files. ZIP entries are streamed in place; the app never extracts the entire archive to phone storage.
3. Review exact player-name matches in file/folder names and any supported embedded name-ID CSV/text or PC ROS metadata. A matching name with a different source ID can be installed under the target ID. Unique SD variants are preferred where source IDs agree; conflicts and shared player IDs are not silently resolved.
4. Same-number-only candidates are shown separately. Enable them only if you confirm that the pack's numbering matches your roster. Unknown anonymous IDs cannot prove a player's identity. When a team-folder and local number-sequence pattern has enough corroboration, the app shows review-only suggestions; manually confirm a candidate only if you know it belongs to that player. A searchable manual selector is available for known files.
5. Install selected missing faces. Byte sizes and ZIP CRC are validated; selected ZIP files are SHA-256 checked against the scan, and every output is SHA-256 verified by readback. No existing faces/rosters are overwritten. A 512 MiB free-space reserve applies when supported by the storage provider. Unknown free space is explicitly shown. Partial failures preserve completed verified files and roll back failed new files when possible.

**Format limits:** Standard ZIP with nested folders and extracted folders supported. RAR/7z and inner compressed archives must be extracted or repacked separately; simply renaming an archive does not work. Large ZIPs take time to scan and stream, and can be scanned without storing extracted copies. A 40,000-entry, 64 GiB decompressed scan budget, 32 MiB per face and bounded metadata parsing protect the app. Embedded maps may conflict; unknown or unsupported files are skipped rather than guessed.

**Verification:** Signed APK built with the previous package/signing key. Synthetic ZIP regression tests passed (name/ID remap, SD selection, exact-ID opt-in, existing faces, manual conflict rejection, team-pattern suggestions, malformed ZIP inputs and selected byte/hash readback). Actual QOL2K target roster parsed successfully, and all 10 private CMG backup/restore fixtures passed. Input SHA-256 hashes unchanged. Actual Android storage-provider writes and real mod-pack identity/display still need a device check. No new gameplay test is needed for this change.

## v2.0 RC1 — MyCareer toolkit (historical)

[Download signed v2.0 RC1 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v2.0/downloads/MyCareer_Creator_v2.0.0-rc.1.apk)

Version code 16, same package and release signing certificate. This is a release candidate on a separate branch, not a replacement for the stable release. Builds on 1.2 RC3 without altering the creator, editor or animation mapping engines. All tools work offline using Android's document picker.

- **Career Creator:** single and batch careers, vanilla and optional SLAM, saved paths, short custom filenames, existing one-time in-game Save As workflow. No changes to career progression.
- **Career Editor:** jersey, supported attributes/tendencies, guarded overall, and optional exact-name SLAM preservation. No skill-point or manual cyberface editing.
- **FaceScan Auto Sync:** close the game, choose a target ROS (the app can reuse the remembered roster), donor ROS that corresponds to an extracted donor face pack, the pack folder, and the writable game directory containing nba2k14.exe. Scan and review the proposed name-to-ID mappings, then install only missing face files. The planner normalizes names conservatively (case, accents and common punctuation), rejects shared or ambiguous identities, invalid IDs, absent assets and duplicate versions of the same ID. Copies are named for the **target** roster's face IDs, not the donor's. Existing face files and both roster files remain unchanged. Files are streamed and verified by SHA-256; if a write fails, completed verified copies are kept and only the failed new file is rolled back when the provider allows it. A 512 MiB reserve is enforced when Android reports free space; otherwise the app warns you. Limitations: this detects missing filenames, not blank/wrong existing faces or game compatibility, and cannot identify unnamed packs without a matching donor roster. Use extracted files, not ZIP/RAR archives. It does not download or redistribute any faces.
- **Backup & Restore:** choose a CMG, optionally use the remembered game folder to include exact-name matching SLAM INIs, then export a ZIP with a manifest and SHA-256 hashes. Restore checks the archive and existing save checksum and exports the identical CMG bytes under a new unused filename. Matching included INIs can be installed directly to the game folder or delivered with the CMG as a ZIP. Standard vanilla backup/restore requires no SLAM. Never overwrites original saves. Store backups outside the game directory.
- **Career diagnostics & SLAM:** retained checksum/progression comparison and Save As helper. Setup guide updated.

**Verification:** desktop JVM tests cover the existing editor/20-player batch/convenience workflows, 10 existing private CMG fixtures for exact backup/restore, malformed and altered archive refusals, and cross-roster face matching with synthetic file inventories (including parsing QOL2K.ROS). All input fixture SHA-256 hashes remained unchanged. APK built and signed with the existing release certificate. Android document providers, actual IFF copies and in-game face display still need a device spot-check. No real face pack or paired donor roster was available in the test workspace. No gameplay verification is claimed for this release candidate. The already tested binary career engine is unchanged; no new multi-game test cycle is requested.

## v1.2 RC3 — Optional SLAM preservation in Career Editor

[Download signed v1.2 RC3 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v1.2/downloads/MyCareer_Creator_v1.2.0-rc.3.apk)

Version code 15, same package and signing certificate. The owner reported that RC2 edited attributes remained intact after a completed game and autosave (record advanced to 2–2); custom animations were absent on the renamed edited save. RC3 resolves the missing-sidecar workflow without changing the binary edit engine.

- Open Career tools → Career Editor and choose your existing CMG. The editor uses the previously selected NBA 2K14 game folder, if Android still grants access.
- **Use SLAM custom animations** is optional and remembers your choice. On first use, the editor searches for the source career's exact filename plus .ini in SLAM/SigExt/rosters and SLAM/GotoShotExt/rosters. An exact valid match enables and remembers SLAM; vanilla users may switch it off at any time. This detects sidecars, not whether SLAM is actually loaded inside the game.
- When enabled, the editor lists the matching INIs. Choose or change the game folder if necessary, or manually select the matching career INIs. No automatic substitution with a roster INI or another career's maps. If no files are found, an enabled export is blocked until you select matching files or turn SLAM off. A partial match is explicitly listed and confirmed.
- Leave SLAM on with the game folder selected to directly install the new filename's matching INIs and export only the new CMG into a writable Android-visible folder. Transfer only that CMG into Windows/Winlator Saves. Without folder access, or if you choose the ZIP option, export the matching ZIP instead. With SLAM off, only a CMG is written.
- Close NBA 2K14 first. Existing CMGs/INIs are not overwritten, including case-insensitive collisions. The direct transaction preflights the output and INI locations, creates and verifies sidecars before the CMG, and rolls back newly created files on an error if the provider permits it. If assignments are unchanged, the original INI bytes are copied exactly.
- For a renamed career that already lacks its INIs (including an earlier RC2 export or in-game Save As), use Career tools → Copy SLAM INIs to Save As name to copy from the original matching career's filename to the exact existing new filename; no need to create a new career or replay a game.

RC3 changes only the animation-detection and export workflow. Attributes, jersey, experimental overall, tendencies and player identity preservation are unchanged. Skill points remain locked. New Android folder detection/installation needs a device spot-check; owner-confirmed native attribute persistence is from RC2.

## v1.2 RC2 — Combined editing preview (historical)

[Download signed v1.2 RC2 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v1.2/downloads/MyCareer_Creator_v1.2.0-rc.2.apk)

Version code 14, same package and release certificate. Retains the owner-confirmed RC1 jersey/SLAM editor and v1.1 batch workflows. Cyberface editing has been removed from UI and engine; every existing face ID is preserved.

**One existing career, one export:** open Career tools → Career Editor, import your CMG, change the jersey number, supported attributes (25–99), shot/drive tendencies (0–100) and optionally the experimental stored overall (25–99). Overall is editable only when both stored values match and are in range; NBA 2K14 may recalculate its actual overall. You can set supported attributes to 99 or reset inputs. Import matching optional SLAM career-specific INIs if desired. Preview and export a new filename; existing output files are refused, and your imported file remains unchanged. Transfer the CMG and any matching SLAM INIs to the game folders. Use your established Save As workflow if necessary.

This preview includes 18 attribute fields (close, mid-range, ball handling, three-point, free throw, standing and driving layup, dunk, standing dunk, block, steal, speed, stamina, vertical, two rebounding fields, quickness, strength), and six shot/drive tendencies. Labels are inferred from field structure, independent historical ratings and fixture comparisons; individual mappings and native persistence still need an in-game test. No isolated edit claims or promise of a guaranteed 99 overall. Skill points and other unmapped fields remain locked: no reliable PC CMG balance field has been established. No change to progression, current team, native animations or career generation.

## v1.2 RC1 — Career editor preview (historical)

[Download signed v1.2 RC1 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v1.2/downloads/MyCareer_Creator_v1.2.0-rc.1.apk)

Version code 13, same package and release certificate. Includes all v1.1 features and RC3's clearer batch buttons. This is a development preview, not a replacement for the stable release.

1. Open **Career tools → Open Career Editor (v1.2 preview)** and choose an existing, drafted CMG.
2. The app shows the controlled player, team, stored progress, cyberface ID and jersey code. Enter an installed cyberface ID (the app does not install the face asset) or a jersey number 0–99. Leave special stored jersey codes unchanged.
3. Optional SLAM: select the exact matching career-specific Name.CMG.ini from SLAM/SigExt/rosters and/or SLAM/GotoShotExt/rosters. Choose an existing assignment from that INI or keep the current one. Ambiguous or missing target assignments can be copied unchanged but cannot be edited. Do not combine changing the cyberface with imported SLAM maps.
4. Enter a new filename, preview the changes, and choose a writable export folder. The app writes and verifies a new CMG (vanilla) or a ZIP containing the CMG and matching SLAM files. It refuses existing destination names. Transfer files to the indicated game folders after closing the game; Android may not expose the private Winlator Saves directory. The editor's optional SLAM export is ZIP-only in this preview; creation/batch hybrid direct install remains available from the main screen.
5. Keep the original CMG and existing INIs. The established one-time in-game Save As workflow and exact-name SLAM alias helper still apply to newly exported saves.

**Safety:** Editor edits only the controlled player's 16-bit cyberface and 7-bit jersey fields, plus checksum. The original byte array is immutable, edits are checked bit-by-bit, and a separate reparse verifies the selector, stored progress, player identities and team membership. The jersey field was inferred by matching 23 original-roster player numbers and 14 of 16 modern-roster reference numbers (two modern assignments differed); high-number values establish the need for seven bits. In-game persistence and cache behavior of the editor remain unverified. Editing attributes, overall, skill points, tendencies, native animations, team reassignment and starting role is intentionally not enabled. The existing creator engine, one-time Save As workaround and initial portrait limitations are unchanged.

## v1.1 RC3 development preview

[Download signed v1.1 RC3 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/development/v1.1/downloads/MyCareer_Creator_v1.1.0-rc.3.apk)

**Preview only.** This build uses the same save-generation engine and signing identity as the prior version. The one-time in-game Save As workaround still applies; permanent native autosave and initial portrait/identity issues are unresolved. Version code 12 updates the installed app, and Android ordinarily disallows downgrades.

- **Remember imported files:** after updating, select a roster and template once. Android's persisted document permissions allow them to be re-opened and validated at launch, along with matching manually selected SLAM INIs or previously discovered matching game-folder INIs. Nothing is uploaded or copied to private app storage; only document references and preferences are remembered. The toggle and Forget remembered files remove saved links without deleting any user files. Files moved, deleted, or no longer accessible must be selected again. Replacing the roster clears the previous animation imports and replacing either input clears the in-session batch queue.
- **Player browser:** browse by name, team, face ID or exact slot, with team filters, queued indicators, and quick navigation to files, players, batch and career tools. Position and overall fields have not been verified and are not displayed.
- **Custom filenames:** leave blank for the usual surname; otherwise enter 1–40 letters, digits, underscores or hyphens, with optional .CMG. Unsafe Windows names and paths are rejected.
- **Batch creation:** select each player, optionally set a filename, and tap Add player to batch. Queue up to 20, then choose Export queued careers. Select a writable Android-visible folder once. Vanilla exports standalone CMGs. SLAM can install matching INIs directly to the selected game folder while exporting individual CMGs, or make separate installer ZIPs. Files are created only after preflight, written and read back per item; collision-safe suffixes are selected across the selected output folder and direct INI locations. An error stops processing, preserves completed files, and keeps unfinished players in the queue while the app remains open. Close NBA 2K14 first, allocate adequate storage, and continue using the one-time Save As guide for every career. Keep originals backed up; private Winlator Saves may still require manual CMG transfer.

**RC3:** Owner confirmed successful RC2 hybrid batch export: both CMGs were exported and the matching INIs were installed in the SLAM folders. RC3 changes only the method chooser, with two full-size styled buttons and separate descriptions. No save or installation logic was changed.

**RC2 batch improvements:** The selected-player section explicitly creates a single career only. The batch button shows the number of queued players and whether SLAM is enabled; confirmation lists all player names. Tap any queued player to open their single-save section (retaining their queued entry and custom filename). The batch report lists each successful player's filename and matching animation-assignment counts. Hybrid export places only CMGs in the chosen export folder; the INIs go into the configured game's SLAM extension roster folders. A ZIP per player contains its matching INIs for manual installation. Partial failures preserve completed careers and keep unfinished players queued.

**Forgot SLAM on an earlier batch?** Enable SLAM, select the game folder and import matching roster INIs. In Batch creation, tap **Add SLAM to existing CMGs** and select up to 20 untouched exported CMGs together. The app requires a byte-identical match to a career generated from the currently imported template and roster, then installs the matching missing INIs using each file's exact name. It skips identical destination files, refuses conflicting files, and does not create or modify any CMG. Already game-written saves, altered files, and exports from a different template are rejected; use the Save As helper when an existing matching career-specific INI needs a new name. Keep NBA 2K14 closed.

Offline validation covers the 20-player limit, valid/rejected names, duplicate players, three output formats, source preservation and existing conversions. Android document permission persistence and actual SAF writes/rollback have not been independently tested on a device. No new gameplay test is required for the owner.

## v1.0.3 RC1 development preview

[Download signed v1.0.3 RC1 APK](https://github.com/Aihoward/MyCareer-Creator/raw/refs/heads/research/v1.0.3/downloads/MyCareer_Creator_v1.0.3-rc.1.apk)

This preview adds read-only career inspection, earlier-save comparison, and a no-overwrite SLAM Save As companion. It uses the existing app ID and signing identity (versionCode 9), so installing it updates the stable app; ordinary Android downgrades are not supported. Back up your saves. This is not a permanent fix for native autosave, selected identity, or portrait refresh. The known one-time in-game Save As remains required for the tested workaround. New Android UI and SAF write flows still need device verification.

**Career tools:** Pick any CMG to inspect its checksum, selected slot, team, face and stored progress field. Optionally select an earlier save to compare with the latest one. No source files are altered, and the current generation template is unchanged. An increased progress field is not proof of an updated game record. For optional SLAM, close NBA 2K14, select the game folder, tap Copy SLAM INIs to Save As name, enter the original generated and new exact filenames, then copy. Both installed extension folders are preflighted before copying; existing identical files are skipped, conflicting files are refused, and only newly created files can be rolled back. No Windows Saves access is required.

## Stable download — v1.0.2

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
7. Optional SLAM: if animations do not carry over to the new filename, close NBA 2K14 and use Career tools > Copy SLAM INIs to Save As name in RC1, or manually make a copy of the generated career-specific INI in each installed SLAM roster directory, named to match the new CMG (e.g. `Edwards2.CMG.ini`). Keep the old INIs, do not overwrite any unrelated file, and ensure SLAM itself is loaded at launch. Standard mode has no INI requirement.

The app does not reset existing draft or season progress, create missing cyberface/animation assets, or guarantee compatibility with every roster. The created MyPlayer may remain in the league. The game can initially display the original MyPlayer portrait and refresh it after a game; occasional identity/portrait mismatches have occurred. In a supplied Porter Jr. comparison, NBA 2K14 rewrote stored first/last-name strings shared by multiple players during Save As; this remains unresolved. Keep disposable templates and backups; the underlying save-generation engine is unchanged in this preview. Normal MyCareer coach decisions determine your starting role.

## Verification

- v1.1 RC1: automated 20-player maximum batch and all previous reliability/SLAM tests passed. Every candidate used identical baseline conversion bytes. The Android release key, package, version and signatures were verified; new Android provider behavior remains an on-device test item.

- RC1: the offline batch checked 519 eligible conversions, 30 destination teams, and 519 optional SLAM payloads. Three incompatible/ambiguous player entries were safely refused. New read-only diagnostics and SLAM alias planning checks passed against the supplied fixture corpus. Native autosave, game-run identity writes and the new Android SAF helper require separate live verification.

- Owner-tested QOL2K conversions: Cooper Flagg, Victor Wembanyama and Anthony Edwards. Career/record/next-game progression and animation persistence verified in-game after save and reload. RC2 hybrid installation confirmed on Odin 3; Edwards' post-game portrait and interview showed the correct player.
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
