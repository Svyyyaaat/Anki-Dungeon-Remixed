"""Checks when the add-on syncs, with a stand-in for Anki's window."""

import importlib
import os
import sys
from concurrent.futures import Future
from types import ModuleType, SimpleNamespace
from unittest.mock import MagicMock

import pytest
from anki.errors import Interrupted

ADDON = os.path.join(os.path.dirname(__file__), "cram_dungeon")


class Hook(list):
    def __call__(self):
        for f in self:
            f()


@pytest.fixture
def anki(monkeypatch):
    """`running` has the syncs that were started, `timers` what waits to be called."""
    a = SimpleNamespace(now=1000.0, playing=True, running=[], timers=[])
    a.mw = MagicMock()
    a.mw.progress.busy.return_value = False
    a.mw.app.activeWindow.return_value = a.mw.app.activeModalWidget.return_value = None
    a.mw.taskman.run_in_background = lambda task, done: a.running.append(done)
    a.hooks = SimpleNamespace(sync_did_finish=Hook(), sync_will_start=Hook())
    aqt, qt = ModuleType("aqt"), ModuleType("aqt.qt")
    aqt.mw, aqt.gui_hooks = a.mw, a.hooks
    qt.QTimer = SimpleNamespace(singleShot=lambda ms, f: a.timers.append(f))
    monkeypatch.setitem(sys.modules, "aqt", aqt)
    monkeypatch.setitem(sys.modules, "aqt.qt", qt)
    monkeypatch.syspath_prepend(ADDON)
    monkeypatch.delitem(sys.modules, "sync", raising=False)
    a.sync = importlib.import_module("sync")
    monkeypatch.setattr(a.sync.time, "monotonic", lambda: a.now)
    a.sync.start(10, lambda: a.playing)
    yield a
    sys.modules.pop("sync", None)


def end(anki, error=None, required=0):
    done = Future()
    if error:
        done.set_exception(error)
    else:
        done.set_result(SimpleNamespace(required=required, NO_CHANGES=0, host_number=0, new_endpoint=""))
    anki.running.pop()(done)


def card_after(anki, minutes):
    anki.now += minutes * 60
    anki.sync.card_given()
    return len(anki.running)


def test_syncs_every_ten_minutes(anki):
    assert card_after(anki, 9) == 0
    assert card_after(anki, 1) == 1
    assert card_after(anki, 20) == 1, "one at a time"
    end(anki)
    assert card_after(anki, 9) == 0
    assert card_after(anki, 1) == 1


def test_counts_from_ankis_own_sync(anki):
    anki.now += 9 * 60
    anki.hooks.sync_did_finish()
    assert card_after(anki, 9) == 0
    assert card_after(anki, 1) == 1


@pytest.mark.parametrize("reason", ["no game", "turned off", "busy", "in use"])
def test_leaves_anki_alone(anki, reason):
    anki.playing = reason != "no game"
    anki.mw.can_auto_sync.return_value = reason != "turned off"
    anki.mw.progress.busy.return_value = reason == "busy"
    anki.mw.app.activeWindow.return_value = object() if reason == "in use" else None
    assert card_after(anki, 60) == 0


def test_the_game_goes_first(anki):
    assert card_after(anki, 10) == 1
    anki.sync.waited_for()
    anki.timers.pop()()
    anki.mw.col.abort_sync.assert_called_once()
    end(anki, Interrupted("", None, None, None))
    assert card_after(anki, 0.5) == 0
    assert card_after(anki, 0.5) == 1, "tries again soon"


def test_a_finished_sync_is_not_stopped(anki):
    card_after(anki, 10)
    anki.sync.waited_for()
    end(anki)
    assert card_after(anki, 10) == 1
    anki.timers.pop()()
    anki.mw.col.abort_sync.assert_not_called()


def test_syncs_when_no_cards_are_left(anki):
    assert card_after(anki, 1) == 0
    anki.sync.deck_finished()
    assert len(anki.running) == 1
    end(anki)
    assert card_after(anki, 9) == 0, "just once"
    assert card_after(anki, 1) == 1
    anki.sync.deck_finished()
    assert len(anki.running) == 1, "one at a time"
    end(anki)
    assert card_after(anki, 0) == 1, "the last answers came after that one had started"


def test_no_cards_left_while_anki_is_in_use(anki):
    anki.mw.app.activeWindow.return_value = object()
    anki.sync.deck_finished()
    assert card_after(anki, 0) == 0
    anki.mw.app.activeWindow.return_value = None
    assert card_after(anki, 0) == 1


def test_goes_on_without_a_connection(anki):
    card_after(anki, 10)
    end(anki, OSError("offline"))
    assert card_after(anki, 10) == 1


def test_leaves_questions_to_anki(anki):
    card_after(anki, 10)
    end(anki, required=2)
    assert card_after(anki, 60) == 0
    anki.hooks.sync_did_finish()
    assert card_after(anki, 10) == 1
