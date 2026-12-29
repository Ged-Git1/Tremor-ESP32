#!/usr/bin/env python3
"""Zero-dependency local HTTP server for the Tremor Control Web Bluetooth app.

Web Bluetooth requires a secure context (https:// or http://127.0.0.1 / localhost),
so opening index.html directly via file:// will disable navigator.bluetooth.
Run:
    python serve.py     (Windows)
    python3 serve.py    (macOS / Linux)
"""

import functools
import http.server
import os
import socket
import sys
import threading
import webbrowser


class QuietHandler(http.server.SimpleHTTPRequestHandler):
    def log_message(self, format, *args):
        pass


def find_free_port(start=8080, tries=20):
    for port in range(start, start + tries):
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
            if s.connect_ex(("127.0.0.1", port)) != 0:
                return port
    return 0


def main():
    web_dir = os.path.dirname(os.path.abspath(__file__))
    port = int(sys.argv[1]) if len(sys.argv) > 1 else find_free_port(8080)
    handler = functools.partial(QuietHandler, directory=web_dir)
    server = http.server.ThreadingHTTPServer(("127.0.0.1", port), handler)
    actual_port = server.server_address[1]
    url = f"http://127.0.0.1:{actual_port}/"
    print(f"Tremor Control Web App running at {url}")
    print("Open this URL in Chrome, Edge, or Brave (Safari does not support Web Bluetooth).")
    print("Press Ctrl+C to stop.")
    if "--no-browser" not in sys.argv:
        threading.Timer(0.4, lambda: webbrowser.open(url)).start()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopped.")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
