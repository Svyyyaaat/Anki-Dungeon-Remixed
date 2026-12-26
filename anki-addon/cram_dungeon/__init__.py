"""
Lets Cram Dungeon on this computer quiz you with your Anki cards: hands the game the next card and
records its answers as normal reviews. Anki has to be open while you play.
"""

from __future__ import annotations

from collections.abc import Callable
from concurrent.futures import Future
from typing import Any

from aqt import gui_hooks, mw
from aqt.operations import on_op_finished
from aqt.utils import tooltip

from . import background, cards, server, sync

# goes up when the game needs a newer add-on
VERSION = 1
# long enough for a sync to finish; the game shows nothing meanwhile
TIMEOUT = 30

_profile_open = False


class NotReady(Exception):
    """No profile is open. The game tries again later when it gets this one."""


def _handle(action: str, params: dict[str, Any]) -> Any:
    if action == "status":
        ready = _profile_open and mw.col is not None
        return {
            "version": VERSION,
            "ready": ready,
            "media": mw.col.media.dir() if ready else None,
        }
    if action == "decks":
        return _on_collection(cards.decks)
    if action == "next":
        deck, exclude = params["deck"], params.get("exclude") or []
        given = _on_collection(lambda col: cards.next_card(col, deck, exclude), leave_review=True)
        mw.taskman.run_on_main(sync.card_given)
        return given
    if action == "card":
        return _on_collection(lambda col: cards.card(col, params["id"]))
    if action == "finish":
        return _change(
            lambda col: cards.finish(
                col, params["key"], params["deck"], params.get("skips") or [], params.get("answer")
            )
        )
    if action == "moreNew":
        return _change(lambda col: cards.more_new(col, params["deck"], params["count"]))
    if action == "deckFinished":
        mw.taskman.run_on_main(sync.deck_finished)
        return None
    raise cards.BadRequest("unknown action")


def _on_collection(task: Callable[[Any], Any], leave_review: bool = False) -> Any:
    """Runs on Anki's own collection thread, so it waits its turn behind syncs and the like."""
    done: Future = Future()

    def finished(future: Future) -> None:
        if error := future.exception():
            # with the profile closing under it, any task can fail
            done.set_exception(error if _profile_open else NotReady())
        else:
            done.set_result(future.result())

    def start() -> None:
        if not _profile_open or mw.col is None:
            done.set_exception(NotReady())
            return
        if leave_review and mw.state == "review":
            # the game takes cards from the same queue: Anki's review screen would lose its place
            mw.moveToState("deckBrowser")
        sync.waited_for()
        mw.taskman.run_in_background(lambda: task(mw.col), finished)

    mw.taskman.run_on_main(start)
    return done.result(TIMEOUT)


def _change(task: Callable[[Any], tuple[Any, Any]]) -> Any:
    """Like _on_collection, for a task that also returns what it changed, so Anki's windows follow."""
    result, changes = _on_collection(task)
    if changes is not None:
        mw.taskman.run_on_main(lambda: mw.col and on_op_finished(mw, changes, None))
    return result


def _opened() -> None:
    global _profile_open
    _profile_open = True


def _closing() -> None:
    global _profile_open
    _profile_open = False


def _start() -> None:
    config = mw.addonManager.getConfig(__name__) or {}
    port = config.get("port", 8766)
    sync.start(config.get("sync_minutes", 10), background.playing)
    try:
        server.start(port, _handle, background.game_came, background.game_left)
    except OSError as e:
        tooltip(f"Cram Dungeon can't use port {port}: {e}", period=8000)


background.start()
gui_hooks.profile_did_open.append(_opened)
gui_hooks.profile_will_close.append(_closing)
gui_hooks.main_window_did_init.append(_start)
