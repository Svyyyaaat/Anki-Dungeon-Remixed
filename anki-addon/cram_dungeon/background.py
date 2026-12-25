"""
Keeps Anki out of sight when the game opened it: nothing pops up over the game, and Anki closes again
once the game is gone. Opening Anki the normal way brings its window back, and then it stays open.
"""

from __future__ import annotations

import os
from typing import Any

from aqt import mw
from aqt.qt import QEvent, QObject, Qt, QTimer, QWidget

from . import sync

# the game sets this for the Anki it opens
ASKED_FOR = "CRAM_DUNGEON_BACKGROUND" in os.environ
# only tell what Anki is doing; anything that asks something still shows up
QUIET = ("ProgressDialog", "MediaSyncDialog")
# the game connects as soon as Anki is ready; without one by then, it was closed again
WAIT_FOR_GAME_MS = 60_000
# a game that is only restarted finds Anki still there
AFTER_GAME_MS = 3_000

_OFF_SCREEN = Qt.WidgetAttribute.WA_DontShowOnScreen

_hidden = False
_closing = False
_games = 0


class _Quiet(QObject):
    def eventFilter(self, obj: QObject | None, event: QEvent | None) -> bool:
        # Qt sends this right before it puts the window on the screen
        if event.type() == QEvent.Type.Show and isinstance(obj, QWidget) and obj.isWindow():
            if type(obj).__name__ in QUIET or obj.windowType() == Qt.WindowType.ToolTip:
                obj.setAttribute(_OFF_SCREEN)
        return False


_quiet = _Quiet()


def start() -> None:
    """Has to run before Anki shows its window, so while add-ons load."""
    global _hidden
    if not ASKED_FOR:
        return
    _hidden = True
    mw.setAttribute(_OFF_SCREEN)
    # with no window on the screen, Qt would quit after the first dialog
    mw.app.setQuitOnLastWindowClosed(False)
    mw.app.installEventFilter(_quiet)
    # Anki was opened a second time: that one only tells this one, and ends
    mw.app.appMsg.connect(_reveal)
    QTimer.singleShot(WAIT_FOR_GAME_MS, _close_if_alone)


def _reveal(*_: Any) -> None:
    global _hidden
    if not _hidden or _closing:
        return
    _hidden = False
    mw.app.removeEventFilter(_quiet)
    mw.app.setQuitOnLastWindowClosed(True)
    shown = mw.isVisible()
    if shown:
        mw.hide()
    mw.setAttribute(_OFF_SCREEN, False)
    if shown:
        mw.show()
        mw.activateWindow()
        mw.raise_()


def game_came() -> None:
    mw.taskman.run_on_main(lambda: _count(1))


def game_left() -> None:
    mw.taskman.run_on_main(lambda: _count(-1))


def playing() -> bool:
    return _games > 0


def _count(change: int) -> None:
    global _games
    _games += change
    if not _games:
        QTimer.singleShot(AFTER_GAME_MS, _close_if_alone)


def _close_if_alone() -> None:
    global _closing
    if not _hidden or _closing or _games:
        return
    if mw.progress.busy() or sync.running() or mw.app.activeModalWidget():
        # syncing, or waiting for an answer
        QTimer.singleShot(AFTER_GAME_MS, _close_if_alone)
        return
    _closing = True
    mw.close()
