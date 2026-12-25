"""Runs the add-on's card logic on a real Anki collection: pip install anki pytest, then pytest anki-addon"""

import os
import sys

import pytest
from anki.collection import Collection

# not through the package: its __init__ needs a running Anki
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "cram_dungeon"))
import cards  # noqa: E402


@pytest.fixture
def col(tmp_path):
    c = Collection(str(tmp_path / "collection.anki2"))
    yield c
    c.close()


def fill(col, deck="JP", count=5, front="q{}"):
    did = col.decks.id(deck)
    for i in range(count):
        note = col.new_note(col.models.by_name("Basic"))
        note["Front"] = front.format(i)
        note["Back"] = f"a{i}"
        col.add_note(note, did)
    return did


def reviews(col):
    return col.db.all("select cid, ease, time from revlog order by id")


def test_decks_have_full_names_and_counts(col):
    fill(col, "Lang::JP", 3)
    found = {d["name"]: d for d in cards.decks(col)}
    assert found["Lang::JP"]["new"] == 3
    assert "Lang" in found


def test_card_has_both_sides_and_its_sounds(col):
    did = fill(col, count=1, front='猫 [sound:neko.mp3] <img src="a b#1.jpg">')
    c = cards.next_card(col, did, [])
    assert "猫" in c["question"] and "a0" in c["answer"]
    assert c["questionAudio"] == [{"file": "neko.mp3"}]
    assert "[anki:play:q:0]" in c["question"]
    assert "a%20b%231.jpg" in c["question"]
    assert c["isNew"] and c["template"] == "Card 1" and c["fields"]["Back"] == "a0"


def test_type_answer_box_is_left_out(col):
    model = col.models.by_name("Basic (type in the answer)")
    note = col.new_note(model)
    note["Front"], note["Back"] = "q", "a"
    did = col.decks.id("T")
    col.add_note(note, did)
    c = cards.next_card(col, did, [])
    assert "[[type:" not in c["question"] + c["answer"]


def test_answer_is_a_real_review_with_its_time(col):
    did = fill(col)
    c = cards.next_card(col, did, [])
    result, changes = cards.finish(col, "k1", did, [], {"id": c["id"], "ease": 3, "ms": 7300})
    assert result == {"saved": True} and changes.study_queues
    assert reviews(col) == [[c["id"], 3, 7300]]
    assert cards.next_card(col, did, [])["id"] != c["id"]


def test_same_check_sent_twice_counts_once(col):
    did = fill(col)
    c = cards.next_card(col, did, [])
    answer = {"id": c["id"], "ease": 1, "ms": 1000}
    cards.finish(col, "twice", did, [], answer)
    assert cards.finish(col, "twice", did, [], answer) == ({"saved": True}, None)
    assert len(reviews(col)) == 1


def test_skipped_cards_are_only_buried_once_the_check_is_over(col):
    did = fill(col)
    first = cards.next_card(col, did, [])
    second = cards.next_card(col, did, [first["id"]])
    third = cards.next_card(col, did, [first["id"], second["id"]])
    assert len({first["id"], second["id"], third["id"]}) == 3
    assert col.get_card(first["id"]).queue == 0
    skips = [{"id": first["id"], "action": "bury"}, {"id": second["id"], "action": "suspend"}]
    result, _ = cards.finish(col, "k3", did, skips, {"id": third["id"], "ease": 3, "ms": 10})
    assert result["saved"]
    assert col.get_card(first["id"]).queue == -3
    assert col.get_card(second["id"]).queue == -1
    assert [r[0] for r in reviews(col)] == [third["id"]]


def test_order_holds_while_reviews_and_new_cards_mix(col):
    did = fill(col, count=12)
    ids = col.find_cards("deck:JP")
    col.sched.set_due_date(ids[:8], "0")
    col.decks.set_current(did)
    expected = [q.card.id for q in col.sched.get_queued_cards(fetch_limit=12).cards]
    seen = []
    for i in range(12):
        c = cards.next_card(col, did, [])
        seen.append(c["id"])
        cards.finish(col, f"o{i}", did, [], {"id": c["id"], "ease": 4, "ms": 10})
    assert seen == expected
    assert sorted(seen) == sorted(ids)


def test_answer_after_anki_was_on_another_deck(col):
    did, other = fill(col), fill(col, "Other")
    c = cards.next_card(col, did, [])
    cards.next_card(col, other, [])
    result, _ = cards.finish(col, "k4", did, [], {"id": c["id"], "ease": 3, "ms": 10})
    assert result["saved"]


def test_answer_for_a_card_done_elsewhere_is_dropped(col):
    did = fill(col)
    c = cards.next_card(col, did, [])
    cards.finish(col, "k5", did, [], {"id": c["id"], "ease": 4, "ms": 10})
    result, _ = cards.finish(col, "k6", did, [], {"id": c["id"], "ease": 3, "ms": 10})
    assert result == {"saved": False}
    assert len(reviews(col)) == 1


def test_no_cards_left_then_more_new_ones(col):
    did = fill(col, count=30)
    for i in range(20):
        c = cards.next_card(col, did, [])
        cards.finish(col, f"n{i}", did, [], {"id": c["id"], "ease": 4, "ms": 10})
    assert cards.next_card(col, did, []) is None
    found, _ = cards.more_new(col, did, 5)
    assert found == 5
    assert cards.next_card(col, did, []) is not None


def test_missing_deck_and_card(col):
    with pytest.raises(cards.BadRequest):
        cards.next_card(col, 12345, [])
    with pytest.raises(cards.BadRequest):
        cards.card(col, 12345)
