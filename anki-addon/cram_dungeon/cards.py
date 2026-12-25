"""What the game asks of Anki, on an open collection. No interface code, so it can be tested on its own."""

from __future__ import annotations

import re
from collections import OrderedDict
from typing import Any

from anki.collection import Collection, OpChanges
from anki.errors import InvalidInput, NotFoundError
from anki.scheduler.v3 import CardAnswer
from anki.sound import SoundOrVideoTag, TTSTag

RATINGS = {
    1: CardAnswer.AGAIN,
    2: CardAnswer.HARD,
    3: CardAnswer.GOOD,
    4: CardAnswer.EASY,
}

# the box for typing the answer only exists in Anki's own review screen
TYPE_ANSWER = re.compile(r"\[\[type:[^\]]*\]\]")

# results of the last checks by the game's own key: if the reply got lost, the game sends the
# check again, and it must not count twice
KEPT_RESULTS = 200
_results: OrderedDict[str, dict[str, Any]] = OrderedDict()


class BadRequest(Exception):
    """The game asked for something that doesn't exist (any more)."""


def decks(col: Collection) -> list[dict[str, Any]]:
    out: list[dict[str, Any]] = []

    def walk(node: Any, parent: str) -> None:
        name = f"{parent}::{node.name}" if parent else node.name
        out.append(
            {
                "id": node.deck_id,
                "name": name,
                "new": node.new_count,
                "learn": node.learn_count,
                "review": node.review_count,
            }
        )
        for child in node.children:
            walk(child, name)

    for top in col.sched.deck_due_tree().children:
        walk(top, "")
    return out


def _select(col: Collection, deck: int) -> None:
    if col.decks.get(deck, default=False) is None:
        raise BadRequest("no such deck")
    if col.decks.get_current_id() != deck:
        col.decks.set_current(deck)


def next_card(col: Collection, deck: int, exclude: list[int]) -> dict[str, Any] | None:
    """The deck's next card in Anki's own order, leaving out those in `exclude`; None if there is none."""
    _select(col, deck)
    for queued in col.sched.get_queued_cards(fetch_limit=len(exclude) + 1).cards:
        if queued.card.id not in exclude:
            return card(col, queued.card.id)
    return None


def card(col: Collection, card_id: int) -> dict[str, Any]:
    try:
        c = col.get_card(card_id)
    except NotFoundError as e:
        raise BadRequest("no such card") from e
    shown = c.render_output()
    return {
        "id": c.id,
        "isNew": c.type == 0,
        "template": c.template()["name"],
        "css": shown.css,
        "question": _side(col, shown.question_text),
        "answer": _side(col, shown.answer_text),
        "questionAudio": [_audio(t) for t in shown.question_av_tags],
        "answerAudio": [_audio(t) for t in shown.answer_av_tags],
        "fields": dict(c.note().items()),
    }


def _side(col: Collection, html: str) -> str:
    return col.media.escape_media_filenames(TYPE_ANSWER.sub("", html))


def _audio(tag: Any) -> dict[str, Any]:
    """In the order of the [anki:play:q:0] references in the text."""
    if isinstance(tag, SoundOrVideoTag):
        return {"file": tag.filename}
    if isinstance(tag, TTSTag):
        return {"text": tag.field_text, "lang": tag.lang, "rate": tag.speed}
    return {}


def finish(
    col: Collection,
    key: str,
    deck: int,
    skips: list[dict[str, Any]],
    answer: dict[str, Any] | None,
) -> tuple[dict[str, Any], OpChanges | None]:
    """
    Ends a check: buries and suspends the cards skipped on the way, then grades the answered one.
    `saved` is false if Anki isn't waiting for that answer any more, e.g. because the card was
    reviewed on another device meanwhile.
    """
    if key in _results:
        return _results[key], None

    _select(col, deck)
    changes = OpChanges()
    for skip in skips:
        ids = [skip["id"]]
        if skip["action"] == "suspend":
            done = col.sched.suspend_cards(ids)
        elif skip["action"] == "bury":
            done = col.sched.bury_cards(ids)
        else:
            raise BadRequest("unknown action")
        changes.MergeFrom(done.changes)

    saved = True
    if answer is not None:
        graded = _answer(col, answer["id"], answer["ease"], answer["ms"])
        if graded is None:
            saved = False
        else:
            changes.MergeFrom(graded)

    result = {"saved": saved}
    _results[key] = result
    while len(_results) > KEPT_RESULTS:
        _results.popitem(last=False)
    return result, changes


def _answer(col: Collection, card_id: int, ease: int, ms: int) -> OpChanges | None:
    if ease not in RATINGS:
        raise BadRequest("unknown ease")
    # Anki takes answers for cards in the current deck's queue; asking for it builds it if needed
    col.sched.get_queued_cards()
    try:
        c = col.get_card(card_id)
        c.start_timer()
        states = col._backend.get_scheduling_states(card_id)
        graded = col.sched.build_answer(card=c, states=states, rating=RATINGS[ease])
        graded.milliseconds_taken = max(0, int(ms))
        return col.sched.answer_card(graded)
    except (InvalidInput, NotFoundError):
        return None


def more_new(col: Collection, deck: int, count: int) -> tuple[int, OpChanges]:
    """Raises today's limit of new cards, like Custom Study; returns how many more there are now."""
    _select(col, deck)
    before = col.sched.get_queued_cards().new_count
    col.sched.extend_limits(count, 0)
    after = col.sched.get_queued_cards().new_count
    return max(0, after - before), OpChanges(deck=True, study_queues=True)
