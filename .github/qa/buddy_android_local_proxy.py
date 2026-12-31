#!/usr/bin/env python3
"""QA-only TLS gateway for Buddy Android emulator to isolated Supabase.

Run inside disposable CI runner, no production project, no hosted URLs.
Never log path/query/auth/request or provider content. No generic open proxy.
"""
from __future__ import annotations
import argparse
import http.client
import ssl
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit

LOCAL_HOST = "127.0.0.1"
EMULATOR_HOST = "10.0.2.2"
MAX_REQUEST = 1_048_576
MAX_RESPONSE = 8_388_608
PATH_METHODS = {
    "/auth/v1/token": frozenset({"POST"}),
    "/auth/v1/user": frozenset({"GET"}),
    "/auth/v1/logout": frozenset({"POST"}),
    "/rest/v1/profiles": frozenset({"GET"}),
    "/functions/v1/student-assistant": frozenset({"POST"}),
}
FORWARD_HEADERS = frozenset({
    "apikey", "authorization", "content-type", "accept",
    "accept-profile", "content-profile", "prefer", "x-client-info",
    "range", "range-unit", "x-request-id",
})
OPERATIONS = {
    "/auth/v1/token": "auth_token",
    "/auth/v1/user": "auth_user",
    "/auth/v1/logout": "auth_logout",
    "/rest/v1/profiles": "profile",
    "/functions/v1/student-assistant": "buddy",
}
RESPONSE_HEADERS = frozenset({
    "content-type", "cache-control", "content-range", "range-unit",
    "www-authenticate", "retry-after", "x-request-id",
})


def valid_target(method: str, path: str) -> bool:
    """Exact allowlisted path; query retained only, never used as upstream URL."""
    if not path.startswith("/") or path.startswith("//") or "\\" in path or "#" in path:
        return False
    parsed = urlsplit(path)
    return (
        not parsed.scheme and not parsed.netloc and not parsed.fragment
        and method in PATH_METHODS.get(parsed.path, frozenset())
        and len(path) <= 8192
    )


def port(value: str) -> int:
    result = int(value)
    if not 1024 <= result <= 65535:
        raise argparse.ArgumentTypeError("port must be in 1024..65535")
    return result


class BuddyProxy(BaseHTTPRequestHandler):
    server_version = "BuddyLocalQA"
    sys_version = ""
    protocol_version = "HTTP/1.0"

    def log_message(self, *args) -> None:
        # BaseHTTPRequestHandler otherwise logs query strings and tokens.
        return

    def reply(self, status: int, body: bytes = b"", headers=()) -> None:
        # Only categorical allowlisted operation and numeric HTTP status.
        try:
            operation = OPERATIONS.get(urlsplit(self.path).path, "other")
        except ValueError:
            operation = "other"
        print(f"BUDDY_QA_HTTP operation={operation} status={status}", flush=True)
        self.send_response_only(status)
        for name, value in headers:
            if name.lower() in RESPONSE_HEADERS:
                self.send_header(name, value)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Connection", "close")
        self.end_headers()
        if body:
            self.wfile.write(body)
        self.close_connection = True

    def forward(self) -> None:
        expected_host = f"{EMULATOR_HOST}:{self.server.server_port}"
        if self.headers.get_all("Host", []) != [expected_host]:
            self.reply(403)
            return
        if not valid_target(self.command, self.path):
            self.reply(404)
            return
        if self.headers.get("Transfer-Encoding") is not None:
            self.reply(400)
            return
        lengths = self.headers.get_all("Content-Length", [])
        if len(lengths) > 1 or (lengths and not lengths[0].isdigit()):
            self.reply(400)
            return
        length = int(lengths[0]) if lengths else 0
        if length > MAX_REQUEST:
            self.reply(413)
            return
        self.connection.settimeout(15)
        try:
            body = self.rfile.read(length)
        except OSError:
            self.reply(408)
            return
        if len(body) != length:
            self.reply(400)
            return
        upstream = http.client.HTTPConnection(LOCAL_HOST, self.server.upstream_port, timeout=15)
        try:
            # Only local Kong; http.client does not follow redirects. Drop Host,
            # Forwarded, X-Forwarded-*, Cookie, proxy and hop-by-hop headers.
            headers = {name: value for name, value in self.headers.items()
                       if name.lower() in FORWARD_HEADERS}
            upstream.request(self.command, self.path, body=body, headers=headers)
            response = upstream.getresponse()
            data = response.read(MAX_RESPONSE + 1)
            if len(data) > MAX_RESPONSE or 300 <= response.status < 400:
                self.reply(502)
                return
            self.reply(response.status, data, response.getheaders())
        except (OSError, http.client.HTTPException):
            self.reply(502)
        finally:
            upstream.close()

    do_GET = forward
    do_POST = forward


class QuietQaServer(ThreadingHTTPServer):
    def handle_error(self, request, client_address) -> None:
        # Never let HTTP server errors print request metadata or traceback.
        return


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--listen-port", type=port, required=True)
    parser.add_argument("--supabase-port", type=port, required=True)
    parser.add_argument("--cert", required=True)
    parser.add_argument("--key", required=True)
    args = parser.parse_args()
    if args.listen_port == args.supabase_port:
        parser.error("listen port must differ from upstream")
    server = QuietQaServer((LOCAL_HOST, args.listen_port), BuddyProxy)
    server.upstream_port = args.supabase_port
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.minimum_version = ssl.TLSVersion.TLSv1_2
    context.load_cert_chain(args.cert, args.key)
    server.socket = context.wrap_socket(server.socket, server_side=True)
    try:
        server.serve_forever()
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
