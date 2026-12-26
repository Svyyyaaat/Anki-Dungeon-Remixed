Cram Dungeon
============

A roguelike that makes you study. Fights, unknown potions and scrolls, loot
and searching all quiz you with cards from your own
[AnkiDroid](https://github.com/ankidroid/Anki-Android) deck. How well and how
fast you answer decides how things turn out, and every answer is a real Anki
review.

Cram Dungeon is a fork of [Shattered Pixel Dungeon](https://github.com/00-Evan/shattered-pixel-dungeon)
by Evan Debenham (itself based on Pixel Dungeon by Watabou) and, like it, is
licensed under the [GNU GPL v3](LICENSE.txt). It is not affiliated with
Shattered Pixel, Anki (Ankitects) or AnkiDroid. The original Shattered Pixel Dungeon README
is kept in [docs/SHATTERED_README.md](docs/SHATTERED_README.md). If you enjoy
the game underneath, consider [supporting Shattered on Patreon](https://www.patreon.com/ShatteredPixel).

## How it works

You need AnkiDroid installed with at least one deck. On the first check the game
asks for permission to use AnkiDroid and lets you pick a deck. Change the deck
any time, mid-run included, in **Settings > Flashcards** (the scroll tab).

A card shows the question and a clock (20 seconds by default, 5 to 60 in
settings). Tap **Show answer**, then grade yourself honestly with **Again** or
**Good** (turn off *Only Again / Good* to get all four Anki buttons). If the
clock runs out the card counts as Again. Grades and times are written back to
AnkiDroid, so playing is reviewing. The game waits while a card is up.

With a keyboard, the keys are the same as in Anki: **space** or **Enter** shows the answer and then
stands for Good, and **1**, **2**, **3**, **4** are Again, Hard, Good, Easy. With *Only Again / Good*,
2 to 4 all mean Good.

Buttons ignore taps for a moment after a card appears or flips, against
accidental clicks. A grey row above the card has **Bury** and **Suspend**, which
swap in another card with a fresh clock, and **Back**: on the answer side it
returns to the question with the clock carrying on where it stopped, and on the
question side it undoes the last bury/suspend. Buries and suspends are only sent
to AnkiDroid once the card is graded, since AnkiDroid can't undo them.

The arrows next to the journal, in the top right corner, sync Anki without leaving the
game (Android; on a computer it happens by itself). AnkiDroid allows that every 2 minutes, and on
mobile data only with **Allow sync on metered connections** turned on in its settings. From
Android 14 on the game also syncs by itself when you enter the dungeon or change floors, at most
every 10 minutes.

### Images and audio

AnkiDroid doesn't let other apps read its media, so the game keeps its own copy.
In AnkiDroid, export a deck (or the whole collection) with **Include media**
ticked and share it to Cram Dungeon, or save the file and use **Settings >
Flashcards > Pictures & sounds > Add from a file**. Exporting the same deck again later only adds
new or changed files. Card audio plays when a side is shown (the answer side
skips sounds already heard on the question) and the ▶ buttons replay it. If a
card refers to files that haven't been imported, it says so under the card.
Text-to-speech fields (`{{tts ja_JP:Field}}`, `[anki:tts]` tags) are read by the
device's TTS voice (turn off with *Read cards aloud*); a language with no voice
installed stays silent. Card audio has its own volume slider in **Settings >
Audio**, next to a mute switch. The game's music and sound effects start at 6/10.

A correct answer scores 1.0 when instant and drops to 0.5 at the time limit.
Hard counts a little lower and Easy a little higher. A miss scores 0, except on a
new card (one never studied before): missing it plays out as if no card was
asked, and the card shows a *New card* note.

| Trigger | What the card does |
|---|---|
| Your attack (melee, thrown weapons, spirit bow, wand bolts) | Accuracy x0.5-1.5, damage x0.75-1.25 |
| An enemy's attack on you (melee, spells such as warlock and shaman bolts, the evil eye's beam) | Evasion x0.5-1.5, damage taken x1.25-0.75 |
| Drinking an unknown potion | Pass: it acts as a helpful potion. Miss: as a harmful one. If it already is that kind it works as itself; otherwise a random potion of that kind takes effect and yours stays unidentified |
| Throwing an unknown potion | The reverse: pass makes it harmful (for whatever it hits) |
| Potion of Strength (or Mastery) | Never comes out of a stand-in. A miss identifies it and it slips from your hands, gone |
| Reading an unknown scroll | Like potions: pass helpful, miss harmful (Rage, Challenge or Psionic Blast) |
| Scroll of Upgrade (or Enchantment) | Never a stand-in. A miss identifies it and the draft carries it away |
| Picking up unidentified gear | Pass reveals whether it is cursed. A fast pass identifies it fully. Each item asks only once: dropping it and picking it up again gives no second try |
| Picking up gold | A pass adds up to +50% gold |
| Passive search while walking | Hidden doors and traps the usual roll would find are only revealed after a passed card (at most one card per 15 turns) |
| Active search | Pass widens the radius by 2 (3 when fast). Miss is a plain search |

**Kanji drawing.** Writing (recall) cards of notes that carry their kanji's
strokes, such as the [All in One Kanji](https://ankiweb.net/shared/info/1862058740)
decks with their *Stroke Data* field (KanjiVG paths), are answered by drawing:
the question shows above a drawing pad with ↶ / ↷ for single strokes, and
*Check* compares the drawing stroke by stroke with the reference (order,
direction and shape, wherever and however big it is drawn on the pad). A wrong
verdict can be overruled with *Disagree*. Drawing cards have their own timer
(*Time to draw*, 45 s by default). The cards stay ordinary Anki cards, scheduled and synced by Anki.

**Kanji decks.** *Settings > Flashcards > Kanji* (also asked once after the first
deck is chosen) sets up one of two writing decks:

- *Learning kanji*: the free [All in One Kanji Deck (Heisig's RTK Order, 6th
  edition)](https://ankiweb.net/shared/info/1862058740) from AnkiWeb, keyword and
  story to kanji. The game links to it if it isn't in AnkiDroid yet, and once it
  is, suspends its recognition cards in one tap so only writing cards come up.
  (AnkiWeb's shared-deck licence doesn't allow passing the deck on, so the game
  doesn't ship it.)
- *Reading, not writing*: the game's own deck, *Cram Dungeon Kanji – Writing*,
  added to AnkiDroid in one tap: the 2,136 Jouyou kanji in school-grade order,
  each prompted by an everyday word with the kanji blanked out (□来 → 未). Built
  by `tools/kanji/build_writing_deck.py` from KANJIDIC2 and JMdict (EDRDG, CC
  BY-SA) and KanjiVG (Ulrich Apel, CC BY-SA 3.0).

Both are normal Anki decks, scheduled and synced by Anki. The kanji deck comes
up once the main deck is done for the day (or is the main deck if none is
chosen); *Deck finished* only shows when both are done. *Off* turns drawing off.

**Momentum.** Good answers in a row bank free checks, played at the score of
the answer that banked them. Every trigger above builds and spends the same
bank: a free check shows *Momentum!* instead of a card. A miss, or 20 turns
without any check, empties it. How quickly it fills is the *Cramming*
setting:

| Cramming | Banks after | Counts as good | Bank size (sewers → demon halls) | Cards per check at 85% correct |
|---|---|---|---|---|
| Often | 2 good answers in a row | score 0.6+ | 3 → 7 | about 1 in 3 |
| Normal | 1 good answer | score 0.5+ | 5 → 9 | about 1 in 4–5 |
| Reduced | 1 passed card, Hard too | score 0.4+ | 8 → 12 | about 1 in 7 |

Each streak starts at half the bank and adds one per further answer.

Known potions and scrolls behave as usual. When the deck has nothing due, the
game offers to switch decks, learn 10 new cards, carry on without cards (only
until you leave that game; cards are back the next time you start or load one),
or save and quit.
Every trigger can be turned off on its own in settings.
With *Soft start* on (off by default), the first 10 checks after starting or
loading a game play without cards, to get into the run first.

Cram Dungeon's own text is translated into the languages the game offers
(`core/src/main/assets/messages/cram/`, and `custom/` for the Oni and the Kitsune); the pictures & sounds import
screen follows the phone's language (`android/src/main/res/values-*/cram_strings.xml`).

## Oni

A class of her own, next to the original six. Cursed things don't scare her: she
can always take them off again. And she has a ball that curses whoever it hits.

- She is unlocked by equipping something cursed.
- Her weapon is the *kanabo*, an iron club. It hits harder than any other starting weapon
  (1–13), but misses more often. Quick right answers make up for most of that, and so do
  enemies that her ball has stunned.
- Throwing the ball takes no turn, but asks a card like any other attack. It lands
  next to whoever it hit. She can pick it up like any thrown weapon, otherwise it
  returns by itself after 50 turns.
- Half the time the ball asks a card when she picks it up. Get it wrong and its
  curse goes off on her. Without cards that happens one time in ten.
- There are 19 curses, one for each that weapons and armor can have. They burn,
  scream, swap places, turn enemies into friends for a while... Some do something
  else after a wrong answer. The same curse does nothing to the same enemy for 20
  turns, so she has to mix them.
- The ball holds 3 curses. It starts with Fire, and learns the curses of the weapons
  and armor she puts on.
- After the Tengu's mask she is a *Keeper* (cursed things don't hurt her at all and
  work against her enemies instead) or a *Spreader* (two curses per throw, and they
  jump over to others nearby).
- With the King's crown she gets *Dodgeball* (the ball bounces from enemy to enemy),
  *Kagome Kagome* (everyone close dances around her, then she guesses who's behind
  her) or the *Straw doll* (everyone attacks a doll, and the enemy it looks like
  feels it).

## Kitsune

A small god whose village is long gone. She turns into the monsters she kills, and
her fox tail sticks out of every one of them.

- She is unlocked by defeating 5 different kinds of monsters in one game.
- Her weapon is the *iron fan*. It's weaker than a sword (1–8) but faster, and many monsters
  do something extra with every hit. She also throws *offering coins*, which don't get
  stuck in enemies and take no time to pick up.
- The tail is an item with 3 charges. It levels up the more it is used, like the Rogue's
  cloak, and holds up to 10 then. It remembers the last kind of monster she killed.
  Tapping it turns her into that monster at once, until she taps it again or runs out of
  charges. They only come back while she is herself.
- As a monster she keeps her health, weapon and armor, but gets one thing that the
  monster can do: walk away from hits like a crab, steal like a thief, fly like a bat...
  There are 49 of them. Some have a button for it, and what is aimed at an enemy asks a
  card.
- The same monster twice in a row costs twice as much. The tail gets tired of it, and
  falls asleep in its slot until she was something else.
- With the Tengu's mask she gets a second tail and remembers two kinds, with the King's
  crown three. She is a *Chimera* (two monsters mixed into one) or a *True Fox* (every
  right attack or defense card makes her harder to hit and more accurate, a wrong one ends it).
- With the crown she also gets *Boss face* (she looks like a boss she has beaten),
  *That's her!* (a monster looks like her, and all others attack it) or *Real shape*
  (every right card burns whoever she sees).

## Playing the new classes without cards

Whatever a right answer does for the Oni and the Kitsune, luck does when no cards are
asked (flashcards or their combat cards turned off, or no deck to ask from): each time
there's a 75% chance that it goes right. Only the True Fox doesn't depend on luck: every
hit of hers counts as two right answers, a miss changes nothing, and an attack she doesn't
dodge ends her streak. Wands don't count. The texts of both say all this then, instead of
talking about cards.

## On a computer

Work in progress, for Linux and Windows (x64). The cards come from the normal Anki program, through
an add-on:

1. Get the test build: open the newest [*Desktop build*](../../actions/workflows/desktop.yml) and
   download the one for your system under *Artifacts* (GitHub wants you to be logged in for that).
2. In Anki, *Tools > Add-ons > Install from file...*, pick `cram_dungeon.ankiaddon` from the
   download and restart Anki. Anki from Flathub works as well.
3. Start the game. Linux: unpack the `.tar.gz` and run `Cram Dungeon/bin/Cram Dungeon`. Windows:
   unpack everything and open `Cram Dungeon/Cram Dungeon.exe`.
4. Pick your deck in *Settings > Flashcards*.

If Anki isn't open, the game opens it in the background, without a window, and Anki closes (and
syncs, if it does that by itself) a few seconds after the game. Opening Anki yourself brings its
window up, and then it stays open. *Settings > Flashcards > Autostart Anki* turns this off.

If Anki syncs by itself, it also does so every 10 minutes while you play (`sync_minutes` in the
add-on's config).

Pictures and sounds come straight from Anki, without an export. If Anki is closed while
a card is up, the game keeps the answer and hands it over once Anki is back.
On Linux the game brings its own Japanese font for cards that don't name one, Noto Sans JP
(SIL Open Font License, in `desktop/src/main/assets/fonts/`).

Not in the desktop version yet: text-to-speech, the kanji decks and kanji drawing. The add-on
only answers programs on the same computer, and refuses web pages.

## Limitations

- AnkiMobile (iPhone, iPad) has no API for other apps, so there is no version for it.
- On Android, card images and audio need a one-off export from AnkiDroid (see above); new
  media needs another export. Text, HTML, styling and furigana (`<ruby>`) work
  straight away.
- Enemy abilities that don't roll to hit (gas vents, summons, debuff fists) don't ask cards.
- The flashcard screens have no Arabic translation yet, they are in English there.

## Building

For Android, with the Android SDK installed:

```
./gradlew :android:assembleDebug
```

The APK lands in `android/build/outputs/apk/debug/`. Test builds are also on the
[releases page](../../releases): the *Android build* workflow builds every push, and
running it by hand publishes a pre-release. Those APKs are signed with the shared
test key in `android/ci-debug.keystore`, which is not meant for Play Store releases. Run the rule tests with
`./gradlew :core:test`.

For a computer, `./gradlew :desktop:debug` starts the game (needs Java 17 or newer), and
`./gradlew :desktop:jpackageImage` makes a folder with the game and its own Java in
`desktop/build/jpackage/`, for the system it is built on. The *Desktop build* workflow does that for
Linux and Windows on every push, and then answers cards in both (`desktop/check-package.sh`).
`python3 anki-addon/build.py` packs the add-on. Its tests need Anki's library:
`pip install anki pytest`, then `pytest anki-addon`.

Code map:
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
