"""A small web server the game talks to. Only programs on this computer can reach it."""

from __future__ import annotations

import json
import sys
import threading
from collections.abc import Callable
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any

HOST = "127.0.0.1"
MAX_BODY = 1 << 20
# Web pages can send requests to this computer too, but not with a header of their own: the browser
# asks for permission first, and never gets it here. So only the game's requests carry this.
HEADER = "X-Cram-Dungeon"


def start(
    port: int,
    handle: Callable[[str, dict[str, Any]], Any],
    came: Callable[[], None],
    left: Callable[[], None],
) -> ThreadingHTTPServer:
    """
    `handle(action, params)` runs on a thread of the server's own; what it raises goes back as the error.
    `came` and `left` tell when a game starts and ends.
    """

    class Handler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"
        timeout = 60

        def do_POST(self) -> None:
            length = int(self.headers.get("Content-Length") or 0)
            if not self._from_the_game() or not 0 < length <= MAX_BODY:
                self.close_connection = True
                self._reply(403, {"error": "not allowed"})
                return
            try:
                request = json.loads(self.rfile.read(length))
                if request["action"] == "stay":
                    self._stay()
                    return
                result = handle(request["action"], request.get("params") or {})
            except Exception as e:
                self._reply(200, {"error": f"{type(e).__name__}: {e}"})
                return
            self._reply(200, {"result": result})

        def _stay(self) -> None:
            # gets no reply: the connection ends when the game does, even if it crashes
            self.close_connection = True
            self.connection.settimeout(None)
            came()
            try:
                self.rfile.read(1)
            except OSError:
                pass
            finally:
                left()

        def _from_the_game(self) -> bool:
            # the Host check stops web pages whose own address was pointed at this computer
            return (
                self.headers.get("Host") == f"{HOST}:{port}"
                and self.headers.get(HEADER) is not None
                and self.headers.get("Origin") is None
            )

        def _reply(self, status: int, body: dict[str, Any]) -> None:
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def log_message(self, *args: Any) -> None:
            pass

    class Server(ThreadingHTTPServer):
        daemon_threads = True
        # so Anki can be restarted right away; on Windows it would let a second program take the port over
        allow_reuse_address = sys.platform != "win32"

    server = Server((HOST, port), Handler)
    threading.Thread(target=server.serve_forever, name="cram-dungeon", daemon=True).start()
    return server
