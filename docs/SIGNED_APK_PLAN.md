# Monster Life 1.1.5 on Windows with the signed APK

The first milestone is a controllable opening scene on Windows x64 using only
the three supplied files. The release milestone is a fresh offline campaign
that can be completed and resumed, with any unavailable content listed.
Phase 1 is implemented. Both source and packaged imports passed on Windows
x64. The signed player reached the opening story with audio in a 340-frame
smoke run and accepted mouse input in the interactive window. The full
offline campaign remains unverified. The initial comparison below uses
`2243a24` as its baseline.

## What matches

All three SHA-256 values matched the supplied checksum list. ZIP integrity
checks passed. The manifest identifies `com.gameloft.android.ANMP.GloftMKHM`,
version 1.1.5, version code 1159, minimum SDK 8 and target SDK 16.

| Input | Bytes | SHA-256 | Baseline player |
| --- | ---: | --- | --- |
| 10919-Monster-Life-v1.1.5.apk | 13,616,101 | `d735d7363a21040b027bc2c3418420abe211066c3fbae4b728b88afd48c31c53` | Rejected |
| main.111.com.gameloft.android.ANMP.GloftMKHM.obb | 108,764,324 | `d11c2ed3512496a0ba7e4cb961aa6032d86b162aeb1f465b8073ec3b20d6c1dc` | Exact match |
| patch.1159.com.gameloft.android.ANMP.GloftMKHM.obb | 29,581,042 | `35ce584e9e6e659702bcc91f39bcea7d91a9ed02b918572b6c575710575bdddf` | Exact match |
| APK member `lib/armeabi-v7a/libMonsterLife.so` | 18,148,219 | `c7334f205a3bdf019e72e1e5877819c242cc979677af01bd359b8bc5544ee297` | Exact match |

The embedded certificate names Gameloft. Its SHA-256 fingerprint is
`2173a248e2b11f9760b9167f398b183c92816cf8fc74afd3c64b22eddf50481c`.
OpenSSL verified the detached CMS signature over CERT.SF with the embedded
certificate. The signed manifest digest and all 100 payload digests matched.
JDK 25 treats this legacy SHA-1 signature as unsigned under its current policy.
The certificate's SHA-1 fingerprint, `ebb8a6588f7289488f8d30d11dc020bc8d4cfb0c`,
matches Softpedia's records for Gameloft's
[Modern Combat Versus](https://mobile.softpedia.com/apk/modern-combat-versus/1.13.6/)
and [Asphalt Nitro](https://mobile.softpedia.com/apk/asphalt-nitro/1.7.1a/).
That supports attribution to Gameloft. A first-party checksum for this exact
release is unverified. Keep the exact APK pin and leave Java security policy intact.

Two read-only comparisons used the supplied APK pin in memory with the
repository's parsers. The AGMOD comparison is against checked-in records.

* [Native audit](../tools/audit_native_compat.py) found one ELF, 31,320 dynamic
  symbol records, 332 named imports, 49,964 relocations and 57 JNI exports.
  The ELF matches the [existing baseline](../reports/native-abi.json).
  Applying the [12-byte renderer repair](../native-host/src/main/java/monsterlife/LibraryInputs.java)
  in memory reproduced the expected derivative hash
  `8dc00b1b897218aefd6120df6d154e494aeb123b2d40ee44033b4f987fdd314c`.
  Reuse the current ARM host, GPU bridge and audio path. Keep the repair in a
  separate cache and preserve the signed APK, extracted original and OBBs.
* [DEX inspection](../tools/inspect_jni_startup.py) counted 246 declarations
  including 22 native methods across the four startup classes. The
  [earlier study](JNI_STARTUP.md) recorded 247 and 22. Extending the inspection
  to the social, push and billing wrappers confirmed the static native
  descriptors invoked by [GameStartup](../native-host/src/main/java/monsterlife/GameStartup.java)
  and the push callback. The missing declaration has not been identified.
  Matching entry points alone cannot establish runtime behavior.

## 1. Import the original set and build a test player (completed)

1. Make this signed set the default. Use one package definition for Python,
   C# and Java. Start with [runtime-lock.json](../tools/windows-player/runtime-lock.json)
   and generate or load the same metadata in each build. Match by size and
   SHA-256 regardless of source filename. Preserve the canonical OBB names.
   Keep AGMOD results as historical evidence. Supporting an additional APK
   later requires its own verified set. The current C# importer uses
   `Single` for the APK and treats every package as mandatory.
2. Update [the EXE importer](../tools/windows-player/Player.cs) and
   [source importer](../tools/portlab/setup.py) together. Accept an external
   folder, verify all files before installing, stage copies under an ignored
   profile directory, then verify the extracted library. Reject unknown,
   mixed, incomplete or corrupt sets without overwriting existing data.
   Give the signed profile its own cache and save root to avoid silently
   reusing an existing Windows ranch.
3. Replace the fixed APK path in [NativeHost](../native-host/src/main/java/monsterlife/NativeHost.java)
   and pass the verified APK to `createDalvikVM`. Resolve the payload and
   analysis paths centrally for LibraryInputs, GameFiles, GameJni,
   LocalRanchVisit, LocalStructures and both Lizardster mount paths. Keep
   overlay data separate from the verified OBBs. Update the path-dependent
   LibraryInputsTest and StatFsTest fixtures.
4. Update the audit, DEX inspector, native and async summaries and relevant
   analysis scripts to use that profile. [Audit tests](../tests/verify_native_audit.py)
   previously expected 4,727 entries and 4,229 files. This set has **4,723
   entries, 4,225 files and 498 directories**. Pin these counts per set,
   retain ELF checks and test renamed, corrupted and missing inputs. Keep
   historical Android observations labeled with their actual provenance.

**Pass when** a clean source import and the rebuilt EXE's `--import` with
`--prepare` accept the supplied folder without AGMOD or manual renaming.
Verify all source hashes again and repeat from cache with networking off.

## 2. Reach a controllable screen on Windows

Use the [standalone build](../tools/windows-player/build.py) for the first
player test. It compiles the Java host and embeds the runtime lock. Use a
fresh `PortableData` beside the EXE for each disposable profile. The optional
import inventory can be absent, as handled by
[RelocationAudit](../native-host/src/main/java/monsterlife/RelocationAudit.java).
The [source runner](../scripts/run-native-host.ps1) also builds native test
fixtures and runs Maven tests. Verify its pinned JDK, compiler and complete
ANGLE directory before running stages, including `load`.

| Test | Evidence required |
| --- | --- |
| Source `-IsolatedRun` with `-Stage load`, then `jni` | Expected library hashes, completed initializers, no unresolved imports and a returning JNI_OnLoad |
| Source `-Stage game -LibraryProfile renderer-bounds -IsolatedRun` | Opening scene at 960×540, continuing render calls, PCM audio and a visible response to scripted input |
| EXE `--smoke`, `--window-test`, then interactive launch | Inspect the actual scene, dismiss narration, enter the shop and return, check mouse drag, Space, Esc and window resizing |

Check `summary.json`, `compat-trace.jsonl`, frame captures and performance
samples under `logs/native-host`. The [known issues](KNOWN_ISSUES.md) describe
false negatives from `first_game_frame`. A process exit code alone is also
insufficient. Compare the first failed call between source and EXE runs.

**Resolved startup blocker.** The signed APK reached `Game.nativeInit`
after 680 initializers and JNI_OnLoad, then stopped at `GetPhoneMAC` on a
Windows PC using Ethernet. [GameJni](../native-host/src/main/java/monsterlife/GameJni.java)
now reports an empty address for the offline guest. The game accepted that
response without needing access to any physical network adapter.

## 3. Prove normal offline play

Start with stock prices, no welcome gift and no fan model. Both the
[desktop shortcut](../Start%20Monster%20Life%20Test.cmd) and EXE currently
enable extra features. Add the same preservation settings to both. Review
the always-invoked combat roster installer and default structure adapter
separately. Record which settings each save needs.

1. **Persistence first.** On a fresh persistent test profile, buy and hatch
   Diggster, feed it, earn quest credit and wait for an actual autosave.
   Restart twice and compare monster, level, balances, timers and quests.
   Test save rotation and interrupted-write recovery on a copy. Back up
   the entire writable filesystem. Isolated runs use a fresh filesystem.
2. **Core loop.** Exercise habitat placement, construction, shop currencies,
   care gestures, leveling, map travel, team selection, victory, defeat,
   rewards and independent recovery for two monsters of one species.
   Repeat after restart. Measure frame pacing, input latency, audio gaps
   and memory during a long session and after focus or display changes.
3. **Campaign.** Record each mandatory quest's prerequisites, actions,
   credit, reward, next unlock and reload result. Start with social 005
   through 006. Recheck all 45 social goals, including early likes. The
   [existing local roster](COMPATIBILITY_MATRIX.md) has 30 random and six
   named recipients for 26 random and five named likes. Test exhaustion
   before later objectives and fix reproducible progression blocks. Check
   visits, care, gifts and local sharing without free skips or save edits.
4. **Optional content.** Test camping structures and fan-made Lizardster on
   separate backed-up profiles. Inventory remaining download prompts and
   distinguish campaign blockers from optional missing DLC. Keep online
   accounts, remote multiplayer and purchases outside the offline target.

## 4. Release checks

Run the full private suite with the signed files and the game-independent
[CI checks](../.github/workflows/source-checks.yml). Test fresh and portable
installs on clean Windows x64, paths with spaces, offline restart, upgrade
and backup restoration. Update the README and its export template, fork
links, source allowlist and manifest. Ship only the host and permitted
dependencies. Keep inputs, derivatives, saves and raw traces local.

Only claim offline campaign completion after a fresh, unaided playthrough
reaches the ending and reloads successfully. Publish the tested scope,
remaining optional gaps and performance measurements with the build.
