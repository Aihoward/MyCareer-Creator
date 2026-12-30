# v1.0.3 research checkpoint — autosave and identity isolation (2026-12-30)

**Experimental, not production.** The signed v1.0.2 APK remains the stable release. This branch contains an offline investigation and an in-memory containment prototype; it does not change the app's engine or produce an installable CMG. No personal saves, game data, game executables, animation packs or signing material are included.

## Reproduce locally

With JDK 17+ (or set `ECJ_JAR` to a local Eclipse compiler JAR and use Java 17+) run:

```sh
bash research/v1.0.3/run.sh generated.CMG pregame-save-as.CMG postgame-autosave.CMG [other-progressed.CMG ...]
```

The first three files must be a matched conversion, native Save As before the first game, and native autosave after the next completed game. This particular experiment expects the progress word to increase by one and the shared-name collision observed in the original Porter case. It is not a general validation tool for arbitrary saves. Extra files are optional; incompatible or unprogressed layouts are refused. Invariants failing after mutation abort rather than being hidden as unsupported layouts. Changes happen only in memory. The script creates and deletes a temporary directory for compiled Java classes; input files are never written.

## Evidence from supplied fixtures

| Observation | Result |
| --- | --- |
| Matched generated → pregame native Save As → postgame native autosave | All CRCs valid; same 8,195,264-byte length |
| Controlled player, team, face | Unchanged across the three |
| Selector progress word | 1 → 1 → 2 |
| Generated → pregame changed bytes | 145,210 |
| Pregame → postgame changed bytes | 70,294 |
| Generated → postgame changed bytes | 214,883 |
| Changed decoded player names | 4 during initial native Save As, 0 during postgame autosave |
| Other players with altered names sharing the selected player's unchanged name pointers | 3 |
| Searches for exact supplied filename stems in ASCII and UTF-16 BE/LE, all bit alignments | 0 matches |

A large part of the pregame native-save diff is outside the small selection record. An area with repeated stride-like data is consistent with cached presentation data, but its meaning is **unverified**. The filename search does not rule out case normalization, hashes, other encodings, external metadata, or runtime-only registration. The data establishes that native saving normalizes a lot more than just a checksum, but does not establish *which* changes make autosave work.

The selected player's first and last names point into shared string pools. The native serializer rewrote the text while leaving the selected player's pointers unchanged, which also changed unrelated players referencing those strings. This is a demonstrable identity issue, separate from the still-unresolved autosave cause. The native Save As workaround nonetheless allowed the tested career to progress.

## Offline containment prototype

`IdentityLab.java` uses the supported production parser to validate the input, then checks the adjacent 0x012f and 0x0130 pool markers and the selected player record. On a disposable in-memory clone, it searches for a zero-filled guarded tail in the smaller pool; conservatively excludes indices that appear in any 0x012f reference pattern at any bit alignment; copies both selected names into distinct fixed-length slots; redirects only the selected player's two name pointers; and recalculates CRC.

It re-parses the clone and verifies player names, IDs, cyberfaces, team membership and the selector/progress word. It also checks that changed bits are confined to the two pointer fields, isolated strings and checksum. For the matched generated fixture, the lab then simulates an overwrite with the actually observed native rewrite text, without printing that text. The other fixtures use synthetic strings. The subsequent parse must show the selected player as the only affected name.

The prototype is **not an established fix** for the selected player's name or native autosave. NBA 2K14 might ignore the newly referenced pool, use other reference encodings, rebuild pools, or rely on an external MyPLAYER profile. Zero bytes and no recognizable pointer patterns are necessary checks, not proof of unused storage. This is why the code is not linked into the APK, and no CMG is written. Do not copy chunks from native saves, change unknown selector bytes, or overwrite existing save files to try to force autosave.

## Offline run results

- **PASS:** matched progression and verified shared-name references; all three CRCs valid.
- **PASS:** generated Porter fixture, Cooper Flagg progression diagnostic, Wembanyama progressed save and the regular progressed template — 1,665 player records and 105 teams per successful isolation run. All non-target identities, faces, memberships and progress retained during the simulated overwrite.
- **SAFE REJECT:** three older/unprogressed or ambiguous-selector inputs (the original Irving, Durant and Edwards test fixtures); no attempted writes to those inputs.
- **PASS:** deliberately corrupted CRC and no-free-space rejection.
- **PASS:** SHA-256 of all 13 local CMG inputs/diagnostics unchanged after inspection.

## Next engineering steps and release gates

1. Retain the 1.0.2 engine as the baseline. Preserve the verified input fixtures read-only and run the old and new regression suites on every proposed change.
2. Investigate whether autosave tracks the imported filename, internal metadata, or the game's registration of a new file. Compare a byte-identical copy under a short unique filename against a game-created Save As and a byte-identical external copy of that native save. In an isolated, licensed game environment, capture the directory inventory and timestamps before and after autosave, then parse the file actually written and reload it. Do not assume the file shown as loaded is the file being written.
3. Isolate the smallest repeatable differences between generated and native-saved files across several matched sets; distinguish roster, cache, career and identity data. Avoid broad copies across player or game contexts.
4. Test the containment hypothesis against the real native serializer on disposable, backed-up copies using both vanilla and an optional SLAM setup; ensure all unrelated player names and faces remain unchanged. If the game rewrites the selected name from the original creator, investigate the actual identity owner rather than hiding the problem.
5. A permanent fix may ship only after first-game autosave, exit/reload, second-game autosave, correct stats/opponent/team record, correct selected face/name, unrelated player identity, and optional SLAM animations are verified. Coach-managed lineup progression is unchanged. Keep the one-time Save As guide until this gate passes. There is no local NBA 2K14 game runtime available to execute these gameplay tests, and the project owner is not being asked to test again; defer live verification to an appropriate test environment or volunteers.

The lab is an engineering checkpoint, not a release candidate or an announcement of solved autosave.

## Broad roster regression (added after owner verified 1.0.2)

Run against a compatible progressed template and user-owned roster:

```sh
bash research/v1.0.3/run-batch.sh roster.ROS progressed.CMG
# Optional QOL fixture includes the two matching SLAM INI entries:
bash research/v1.0.3/run-batch.sh QOL2K.ROS progressed.CMG rosters.zip
```

The batch independently checks candidate eligibility for every named single-team roster entry before invoking the production generator. Every eligible output must match an independently constructed expected byte array, valid CRC, selected slot/team, unchanged progress, safe filename and standard export. A full reparse is performed for one output per destination team to compare all decoded player identities and team memberships against the source. The optional QOL SLAM fixture verifies both complete map contents and matched filenames on every output; it intentionally expects unchanged entries for this particular matched ROS/CMG pair. The collision allocator is exercised across the entire batch. No output saves or INIs are written.

Latest run: **522 single-team entries, 519 eligible outputs, 504 cross-team conversions, 3 verified safe refusals** (two missing/ambiguous name-face matches, one different/ambiguous team). All 30 destination teams re-parsed, 519 unique filenames allocated, all 519 sets of optional SLAM payloads verified. Source ROS and CMG bytes unchanged. These are structural results, not 519 in-game playtests.

Development and release sequence: see [ROADMAP.md](ROADMAP.md).
