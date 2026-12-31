# Rapid development plan: 1.0.3 → 1.1 → 1.2

Goal: advance the code in isolated increments, reuse the existing private fixture corpus, and avoid requiring a new MyCareer playthrough for every feature. Target same-day development/preview builds where feasible, not an unconditional same-day stable release. Keep the verified 1.0.2 release available and do not merge experimental save-format changes until they are demonstrated safe.

## 1.0.3 — Reliability first

- [x] Compare the native Save As, generated and progressed saves; identify shared-name overwrite issue.
- [x] Prototype private-name reference containment in memory.
- [x] Add a broad, read-only batch regression for all supported current-team players; validate outputs, refusal boundaries, filename collisions, and SLAM maps.
- [ ] Investigate actual autosave destination/registration and separate native identity owner from presentation data. Only make a save-engine change if its layout and invariants are verified; never blindly transplant unknown career sections.
- [x] Add a read-only health check/report for imported saves (type, checksum, selected player/team/face and verified progress field). Make the known one-time native Save As path clear until a replacement is proven.
- [x] Add the optional exact-name SLAM Save As helper; no roster import or private Saves access required. Offline validation and signing passed; Android provider writes are not device-tested.
- [ ] Candidate gate: as practical, test a new career, play one game, let autosave finish, exit/reload and verify record/opponent/stat changes, face/portrait, and CPU/player animations. If proposing a standalone autosave fix, a second autosaved game and comparison against the baseline are needed to show persistence. Prefer volunteer testing rather than asking the owner to replay many careers. A checksum or a simulated overwrite is not proof of native behavior.

## 1.1 — Convenience without changing the save engine

Develop on a separate branch from a verified baseline, even while native save behavior is investigated.

- [x] Remember opted-in roster and template document choices and SLAM game folder across app launches with persisted Android document permissions; detect revoked/missing files and revalidate inputs.
- [x] Improve searchable player selection and team filters, preview identity/team/cyberface; only add overall/position when their fields are verified.
- [x] Support safe custom save names and consistent sidecar filenames, no accidental overwrites.
- [x] Batch creation/queue with a manifest and collision-safe names. Reuse one validated template, export each output incrementally, bound memory and storage use, report per-player results. Do not generate every player to the user's device by default.
- [x] Preserve standard/vanilla, optional SLAM, ZIP fallback, and manual CMG transfer for private Winlator saves.
- [ ] Validate permissions and failure recovery on Android. Most tests are app interaction and byte/ZIP checks, not gameplay.

The v1.1 RC1 implementation caps the queue at 20 and returns an in-app per-player report (not a separate manifest file); it keeps position and overall hidden pending field verification. Signed preview and automated regression complete.

## 1.2 — Career customization

- First build a read-only inspector/editor foundation, with before/after preview, verified field boundaries, range checks, CRC, backup and save-as-new behavior.
- Add only fields whose location, representation and persistence are established for a supported format. Candidate features include jersey number, attributes, tendencies, skill points and animation customization; not all are known yet or guaranteed for the first 1.2 build.
- Team reassignment, starting lineup, original MyPlayer removal and embedded identity edits are high-risk; keep disabled until native-game behavior is shown correct. Never force a starting role in a way that corrupts the coach progression.
- For SLAM, distinguish externally supplied animation assignment changes from native animation fields. Preserve optionality and avoid modifying existing INIs without consent/backup.

**v1.2 RC1 implementation:** independent editor screen, controlled-player face ID and jersey value edits only, before/after confirmation, new-name-only export, exact bit-diff verification and CRC/reparse. Optional existing-career SLAM assignment copy with ambiguous-key refusals and matching-name ZIP. Native edit persistence, Android storage-provider behavior, attribute/overall/tendency/skill-point layout and direct SLAM installation from the editor remain future work. No new owner gameplay required.

## Testing and release workflow

1. Run existing engine/SLAM regressions, the v1.0.3 identity lab, and new broad roster batch tests after each relevant change. Check fixture digests before/after; never upload fixtures or keys to the repository.
2. Use unsigned/debug or properly labeled signed pre-release builds on separate branches for unverified features. Stable APK stays at the last verified version.
3. Bundle UI tests into one short device session, and any necessary gameplay into one coordinated test per changed engine behavior (not one career per UI feature). Use the matching existing templates and a disposable new save; no need for the owner to repeatedly collect/send files. Vanilla native progression and SLAM-specific native behavior are separate verification cases, so volunteer coverage remains valuable.
4. Build/sign with the existing release key, verify package/version/signature and publish a release only at the appropriate verification level. Maintain accurate release notes; avoid calling an untested engine modification a permanent fix.

RC2 decision after owner RC1 testing: cyberface edits are out of scope. Keep the chosen player's face ID read-only; jersey editing and optional external SLAM assignments remain. Prepare/build RC2 when the execution environment is available. Continue research on attributes and skill points rather than testing face IDs.


RC2 combined preview: remove cyberface editing; add an allowlisted experimental ratings/tendency schema, guarded paired stored overall edit, reset/max supported attributes controls, one copy export. Skill points are not exposed until a verified PC save offset/encoding is established. The editor checks exact modified bit boundaries, CRC, reparse, identity, every face ID, and team membership. Native persistence and labels must be checked together on a disposable copied career.


RC3: owner-confirmed RC2 attribute persistence and successful native autosave after completing a game. Prior editor exported a new CMG without its SLAM INIs unless manually imported. Added optional remembered SLAM toggle, exact-name detection in the previously selected game folder, direct matching INI + CMG transaction, preserved byte-identical unchanged maps, ZIP fallback, and missing-match warnings/refusal. No new save field or career-generation changes. No further full game needed to validate the new installation flow.
