Building Cram Dungeon
=====================

For Android, with the Android SDK installed:

```
./gradlew :android:assembleDebug
```

The APK lands in `android/build/outputs/apk/debug/`. It is signed with the public test key in
`android/ci-debug.keystore`, so it doesn't install over a release, see [Signing](#signing). Run the rule
tests with `./gradlew :core:test`.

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

## Signing

Android only installs an update over a game (and keeps its saves) if both have the same key. The releases
and the APKs of the *Android build* workflow are signed with a private key, which is in the repository
secret `ANDROID_SIGNING_KEY`. Without that secret the workflow uses the public test key, and *Release*
stops.

Earlier builds had the public key. `android/sign.sh` makes the public key vouch for the private one, so the
game still installs over those builds and keeps their saves. From then on, phones with Android 9 or newer
only accept the private key. Older ones can't change keys and still go by the public one. *Android signing
check* tries all of that on emulators, with a key made up for it.

This makes such a key, for 30 years:

```
openssl req -x509 -newkey rsa:4096 -sha256 -nodes -days 10950 -subj "/CN=Cram Dungeon" -keyout cram-dungeon-key.txt -out cram-dungeon-key.txt
```

The whole text of the file is the secret. Keep the file somewhere safe and never commit it: GitHub doesn't
show a secret again, and without the key nobody can update the game any more. Players would have to delete
it with their saves and install it anew.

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
