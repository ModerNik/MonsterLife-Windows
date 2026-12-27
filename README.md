# Monster Life for Windows

Play Monster Life offline on Windows x64 using your own matching Android game files. This community preservation project runs the ARMv7 game logic through unidbg and Dynarmic, renders its graphics with ANGLE, and plays PCM audio through the Windows host.

## A note from the fans

We missed raising monsters on our little islands, so we made this free Windows player to help other fans return to theirs. This is a fan project we run for love of the game. Please respect the creators' work. Please don't sell copies of the game or use its files for unlawful purposes. If you hold rights to material published here and believe it infringes your rights, contact us through [GitHub Issues](https://github.com/ModerNik/MonsterLife-Windows/issues). We'll review the report and take down infringing material. Enjoy your time back on the island!

我们一直记得在岛上养怪物的日子，做这个免费的 Windows 版，就是想让喜欢《Monster Life》的人还能回来玩。这是粉丝为爱发电的非盈利项目。请尊重原作者，请勿利用游戏文件牟利或用于违法用途。如有权利人认为本项目发布的内容侵权，请通过 [GitHub Issues](https://github.com/ModerNik/MonsterLife-Windows/issues) 联系我们。我们会核实并下架侵权内容。欢迎回岛，希望大家玩得开心！

## What works

The player opens maximized and renders at **2560×1440** with a **60 FPS** target. Resizing fits the 16:9 picture to your window and keeps mouse input aligned. The status bar shows the render resolution and frame rate. Original textures retain their original detail. Loading and scene changes can briefly interrupt rendering and audio.

The desktop test build reaches the island, monster care, local saves and the original quest interface. The offline social mode has six named neighbors and thirty random keepers. Playtests visited all 36 ranches and found 21 monster species. The original game counted visits, likes, and care for a substituted water monster. Full campaign coverage and deployment on a clean Windows installation are still being tested.

Use the mouse to tap and drag, **Space** to shake, and **Esc** to go back. In Social, Fern has all seven monsters mentioned by name in the social quests. Choose **Visit Random**, then **Next** to visit additional keepers. Each keeper accepts one like. Wait until the matching quest is active if you want the vote to count.

### Lizardster in source builds

The desktop launcher and Windows player built from this branch support Lizardster. The older v0.1.1 download predates this change. Open **Shop → Monsters → Lizardster** once your ranch meets the game's requirements. The egg costs **6,000 Friend Stones**. Other missing DLC can still prompt for a download.

The player combines a fan-made paper model with a compatible rig and animations from your own game files. It checks both expansion files and builds a local cache under `runtime/native-host/signed-115/lizardster-v1` (allow about 150 MiB). Your APK and OBB files stay unchanged.

Before loading an existing ranch for the first time, the player copies the main save and any backup save to `runtime/native-host/signed-115/before-lizardster-v1`. Keep a separate copy of the whole `runtime/native-host/signed-115/fs` folder with the game closed. If you roll back to an older build, restore a ranch from before acquiring Lizardster.

## Play with the signed APK

Use a player built from this fork with your own signed Android 1.1.5 backup
(version code 1159). Put these three files together in one folder.

~~~text
10919-Monster-Life-v1.1.5.apk
main.111.com.gameloft.android.ANMP.GloftMKHM.obb
patch.1159.com.gameloft.android.ANMP.GloftMKHM.obb
~~~

Names may differ. Keep the APK and both OBBs intact. Remove unrelated APKs
and OBBs from the import folder. The player checks size and SHA-256 against
[the runtime lock](tools/windows-player/runtime-lock.json), then verifies the
ARM library. The [signed APK plan](docs/SIGNED_APK_PLAN.md) lists the exact
hashes. The old AGMOD APK is unsupported.

Run **MonsterLife-Windows-x64.exe** and select that folder, or put the files
beside the EXE. The first launch needs internet access to download any missing
Java, ANGLE and library dependencies. Subsequent launches use the local cache.
The launcher's offline social features, welcome letter and Lizardster overlay
remain enabled. They leave the source files untouched.

For portable play, create an empty `PortableData` folder beside the EXE before
launch. Otherwise the data root is `%LOCALAPPDATA%/MonsterLife-Windows`.
Back up `runtime/native-host/signed-115/fs` inside that root with the game
closed. Keep the whole directory together. Older profiles stay separate.
If validation fails, move the affected `original/signed-115` cache aside
and import the complete set again. Session logs are under `logs/native-host`.

???????? 1.1.5 APK ??? OBB ????????????????
???????? EXE ??????????????????????????
?????????????????????????????

## Build from source on Windows x64

Use Python 3.11 or later, PowerShell and a working Direct3D graphics driver. Run the commands below from the repository root. The desktop host uses the Windows x64 ANGLE libraries from the Android SDK emulator package. The tested package revision was 28.0.25. For a source build, copy `libEGL.dll`, `libGLESv2.dll` and `d3dcompiler_47.dll` from `lib64/gles_angle` into `runtime/native-host/angle`. The host also supports the old `runtime/android71/sdk/emulator/lib64/gles_angle` location. The released EXE handles this setup automatically.

1. Set `$backup` to the folder containing the three files. The importer
   verifies them and installs a private copy under `original/signed-115/`.

   ~~~powershell
   $backup = 'D:/Games/Monster Life'
   python tools/portlab/setup.py --import-sample $backup
   python tools/audit_native_compat.py
   python tests/verify_native_audit.py
   ~~~

2. Install the pinned JDK and build the host. To build the standalone EXE
   in `build/windows-player`, also run the last command.

   ~~~powershell
   powershell -ExecutionPolicy Bypass -File scripts/ghidra-setup.ps1
   powershell -ExecutionPolicy Bypass -File scripts/run-native-host.ps1 -BuildOnly
   python tools/windows-player/build.py
   ~~~

3. Double-click **Start Monster Life Test.cmd**. The first build downloads the toolchain and Maven dependencies. The interactive launcher builds from source. Back up the whole `runtime/native-host/signed-115/fs/` directory with the game closed to preserve your progress and local social data. Session diagnostics are under `logs/native-host/`.

The installation above targets one tested package set. The APK and OBBs are supplied separately by the player. Original online services and purchases are unavailable. The desktop build uses the renderer-bounds compatibility profile and generates its working library locally.

## Development

The Java host, adapters and tests live in [native-host](native-host). The full local suite passed 121 tests with the Windows runtime and private inputs. GitHub CI checks the source manifest and runs a selection of game-independent Java tests. For source verification on a fresh extracted GitHub source archive, run `python tools/export_portlab_sources.py --verify-candidate .`.

- [Project status and reproducible gameplay checks](docs/PROJECT_STATUS.md)
- [Compatibility matrix](docs/COMPATIBILITY_MATRIX.md) and [known issues](docs/KNOWN_ISSUES.md)
- [Native loading and rendering](docs/NATIVE_STARTUP.md)
- [Dependencies and upstream notices](docs/THIRD_PARTY.md)

## License

The original Windows host, adapters and tools are available under the [MIT License](LICENSE). Dependencies keep their upstream licenses. Monster Life and its game assets belong to their respective owners. This is an independent fan project.
