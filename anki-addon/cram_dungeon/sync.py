"""
Syncs Anki now and then while a game is running. Without a window: Anki's own way to sync would put
one over the game. Anything Anki has to ask about waits for the sync Anki does when it closes.
"""

from __future__ import annotations

import time
from collections.abc import Callable
from concurrent.futures import Future

from anki.errors import Interrupted, SyncError, SyncErrorKind
from aqt import gui_hooks, mw
from aqt.qt import QTimer

LOOK_EVERY_MS = 5_000
# without a card for this long, there is no point in waiting for the next one
IDLE_SECONDS = 30
# Anki does nothing else during a sync, so with a slow connection the game's next card goes first
PATIENCE_MS = 2_000
RETRY_SECONDS = 60

_every = 0.0
_playing: Callable[[], bool]
_next = 0.0
_asked = 0.0
_running = 0
_syncs = 0
_give_up = False
_finished = False


def start(minutes: float, playing: Callable[[], bool]) -> None:
    global _every, _next, _playing
    if minutes <= 0:
        return
    _every = minutes * 60
    _playing = playing
    _next = time.monotonic() + _every
    gui_hooks.sync_did_finish.append(_synced)
    mw.progress.timer(LOOK_EVERY_MS, _look, True, False, parent=mw)


def _synced() -> None:
    """Also after a sync of Anki's own, which can have settled what this one couldn't."""
    global _next, _give_up
    _next = time.monotonic() + _every
    _give_up = False


def running() -> bool:
    return _running != 0


def card_given() -> None:
    """The best moment: the player has to think about it first."""
    _sync_if_due()


def deck_finished() -> None:
    """There are no cards left, so the player may leave: syncs now, or as soon as it can."""
    global _finished
    _finished = True
    _sync_if_due()


def waited_for() -> None:
    """The game wants something from Anki, and gets it after the sync."""
    global _asked
    _asked = time.monotonic()
    if _running:
        this = _running
        QTimer.singleShot(PATIENCE_MS, lambda: _abort(this))


def _abort(sync: int) -> None:
    if _running == sync and mw.col:
        mw.col.abort_sync()


def _look() -> None:
    if time.monotonic() - _asked > IDLE_SECONDS:
        _sync_if_due()


def _sync_if_due() -> None:
    global _running, _syncs, _finished
    if not _every or _running or _give_up or not _playing():
        return
    if time.monotonic() < _next and not _finished:
        return
    # can_auto_sync: logged in, and not turned off in Anki's settings
    if not mw.col or not mw.can_auto_sync() or mw.progress.busy():
        return
    if mw.app.activeWindow() or mw.app.activeModalWidget():
        # someone is doing something in Anki
        return
    _finished = False
    _syncs += 1
    _running = _syncs
    col, auth, media = mw.col, mw.pm.sync_auth(), mw.pm.media_syncing_enabled()
    gui_hooks.sync_will_start()
    mw.taskman.run_in_background(lambda: col.sync_collection(auth, media), _done)


def _done(future: Future) -> None:
    global _running, _next, _give_up
    _running = 0
    if not mw.col:
        return
    # from here on like Anki does it
    mw.col._load_scheduler()
    mw.col.models._clear_cache()
    gui_hooks.sync_did_finish()
    mw.reset()

    error = future.exception()
    if isinstance(error, Interrupted):
        _next = time.monotonic() + min(RETRY_SECONDS, _every)
    elif error:
        print(f"Cram Dungeon: sync failed: {error}")
        _give_up = isinstance(error, SyncError) and error.kind is SyncErrorKind.AUTH
    else:
        out = future.result()
        mw.pm.set_host_number(out.host_number)
        if out.new_endpoint:
            mw.pm.set_current_sync_url(out.new_endpoint)
        # one side has to replace the other: Anki asks which
        _give_up = out.required != out.NO_CHANGES
