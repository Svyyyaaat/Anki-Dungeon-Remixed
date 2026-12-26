"""Checks the add-on's web server without Anki."""

import http.client
import json
import os
import socket
import sys
import threading

import pytest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "cram_dungeon"))
import server  # noqa: E402


@pytest.fixture
def game():
    with socket.socket() as s:
        s.bind((server.HOST, 0))
        port = s.getsockname()[1]
    came, left = threading.Event(), threading.Event()
    srv = server.start(port, lambda action, params: [action, params], came.set, left.set)
    yield port, came, left
    srv.shutdown()
    srv.server_close()


def send(port, action, extra=""):
    body = json.dumps({"action": action})
    s = socket.create_connection((server.HOST, port), timeout=5)
    s.sendall(
        f"POST / HTTP/1.1\r\nHost: {server.HOST}:{port}\r\n{server.HEADER}: 1\r\n{extra}"
        f"Content-Length: {len(body)}\r\n\r\n{body}".encode()
    )
    return s


def test_answers_the_game(game):
    with send(game[0], "status") as s:
        reply = http.client.HTTPResponse(s)
        reply.begin()
        assert reply.read() == b'{"result": ["status", {}]}'


def test_refuses_web_pages(game):
    with send(game[0], "status", "Origin: http://example.com\r\n") as s:
        assert s.recv(4096).startswith(b"HTTP/1.1 403")


def test_notices_the_end_of_the_game(game):
    port, came, left = game
    s = send(port, "stay")
    assert came.wait(5)
    assert not left.wait(0.5)
    s.close()
    assert left.wait(5)
