Building Cram Dungeon
=====================

For Android, with the Android SDK installed:

```
./gradlew :android:assembleDebug
```

The APK lands in `android/build/outputs/apk/debug/`. It is signed with the shared test key in
`android/ci-debug.keystore`, which is not meant for the Play Store. The releases use the same key and the
same package name, because Android only updates a game (and keeps its saves) if both stay the same. Run
the rule tests with `./gradlew :core:test`.

For a computer, `./gradlew :desktop:debug` starts the game (needs Java 17 or newer), and
`./gradlew :desktop:jpackageImage` makes a folder with the game and its own Java in
`desktop/build/jpackage/`, for the system it is built on. The *Desktop build* workflow does that for
Linux and Windows on every push, and then answers cards in both (`desktop/check-package.sh`).
`python3 anki-addon/build.py` packs the add-on. Its tests need Anki's library:
`pip install anki pytest`, then `pytest anki-addon`.

## Releasing

1. Raise `appVersionCode` and `appVersionName` in `build.gradle`. The game offers a release as an update
   if its number is higher than its own.
2. Write what's new in `.github/release-notes.md`.
3. Run the *Release* workflow on the default branch. It builds and checks everything and publishes it as
   `v<version>`. With *prerelease* ticked nobody is offered it; untick *Set as a pre-release* on the
   release's page to make it a proper one.

The files of a release always have the same names, since the game and the README look for them.
*Android update check* installs an old version on an emulator, lets it find the newest release and installs
that over it. The game leaves downloading to the browser on phones: with the permission to install apps
(`REQUEST_INSTALL_PACKAGES`), Play Protect may block it as harmful.

## Code map

- `core/src/main/java/com/cramdungeon/`: check queue, combat momentum,
  pickup and search rules, settings tab and deck picker.
- `core/src/main/java/com/cramdungeon/oni/`: the Oni. The game's own code calls into
  it through `OniHooks`; her pictures are in `core/src/main/assets/custom/`, her texts
  in `core/src/main/assets/messages/custom/`.
- `core/src/main/java/com/cramdungeon/kitsune/`: the Kitsune, in the same way, through
  `KitsuneHooks`. The tails on the monsters are in `core/src/main/assets/sprites/fox/`.
- `core/src/main/java/.../items/potions/AnkiPotions.java`,
  `.../items/scrolls/AnkiScrolls.java`: the potion and scroll rules.
- `core/src/main/java/com/cramdungeon/CardMedia.java`: reads media out of
  `.apkg`/`.colpkg` exports into the game's media folder.
- `android/src/main/java/com/cramdungeon/android/`: the AnkiDroid content
  provider bridge, the WebView card overlay (which serves card media and plays
  audio) and the media import screen.
- `desktop/src/main/java/com/cramdungeon/desktop/`: the same for the desktop game. The card page runs in
  JavaFX's browser, which draws into a texture instead of a window.
- `anki-addon/`: the add-on for desktop Anki that the desktop game talks to.
- `core/src/main/assets/anki/`: the card page and its chrome.
- `tools/art/`: scripts that generate the launcher icon and title logo.
- `tools/scenes/`: scripts that build the 3D places on the character screens.

The upstream snapshot this fork started from is
00-Evan/shattered-pixel-dungeon@57a4e06a4caf162446d1c28caa7983f0493fecf0.
