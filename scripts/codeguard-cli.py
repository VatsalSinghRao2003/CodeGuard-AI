#!/usr/bin/env python3
"""
CodeGuard AI local CLI (stdlib Python only — zero third-party dependencies).

Environment variables:
  CODEGUARD_URL    Base API URL (default: http://localhost:8080/api/v1)
  CODEGUARD_TOKEN  Bearer JWT access token for authenticated endpoints

Commands:
  status
  login [--email EMAIL]
  scan-zip <file> [--repo NAME] [--org ID]
  report <review-id> --format json|sarif|pdf -o <out>
  ai-status
"""

import argparse
import getpass
import json
import mimetypes
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid


DEFAULT_BASE_URL = "http://localhost:8080/api/v1"


def get_base_url() -> str:
    return os.environ.get("CODEGUARD_URL", DEFAULT_BASE_URL).rstrip("/")


def get_token() -> str | None:
    token = os.environ.get("CODEGUARD_TOKEN")
    return token.strip() if token else None


def build_headers(token: str | None = None, content_type: str | None = None) -> dict[str, str]:
    headers: dict[str, str] = {"Accept": "application/json"}
    if content_type:
        headers["Content-Type"] = content_type
    if token:
        headers["Authorization"] = f"Bearer {token}"
    return headers


def request_json(
    method: str,
    url: str,
    *,
    token: str | None = None,
    payload: dict | None = None,
    raw_body: bytes | None = None,
    content_type: str | None = None,
    timeout: int = 30,
) -> tuple[int, dict | list | str]:
    body = raw_body
    ctype = content_type
    if payload is not None:
        body = json.dumps(payload).encode("utf-8")
        ctype = "application/json"

    req = urllib.request.Request(
        url,
        data=body,
        headers=build_headers(token=token, content_type=ctype),
        method=method,
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            text = resp.read().decode("utf-8", errors="replace")
            try:
                return resp.status, json.loads(text) if text else {}
            except json.JSONDecodeError:
                return resp.status, text
    except urllib.error.HTTPError as exc:
        err_text = exc.read().decode("utf-8", errors="replace")
        try:
            err_body: dict | list | str = json.loads(err_text) if err_text else {}
        except json.JSONDecodeError:
            err_body = err_text
        return exc.code, err_body


def encode_multipart(fields: dict[str, str], file_field: str, file_path: str) -> tuple[bytes, str]:
    boundary = f"----CodeGuardBoundary{uuid.uuid4().hex}"
    chunks: list[bytes] = []

    for name, value in fields.items():
        chunks.append(f"--{boundary}\r\n".encode("utf-8"))
        chunks.append(
            f'Content-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode("utf-8")
        )

    filename = os.path.basename(file_path)
    guessed_type = mimetypes.guess_type(filename)[0] or "application/zip"
    with open(file_path, "rb") as fh:
        file_bytes = fh.read()

    chunks.append(f"--{boundary}\r\n".encode("utf-8"))
    chunks.append(
        (
            f'Content-Disposition: form-data; name="{file_field}"; filename="{filename}"\r\n'
            f"Content-Type: {guessed_type}\r\n\r\n"
        ).encode("utf-8")
    )
    chunks.append(file_bytes)
    chunks.append(f"\r\n--{boundary}--\r\n".encode("utf-8"))

    body = b"".join(chunks)
    content_type = f"multipart/form-data; boundary={boundary}"
    return body, content_type


def print_json(data: object) -> None:
    print(json.dumps(data, indent=2, sort_keys=False))


def cmd_status(_args: argparse.Namespace) -> int:
    base = get_base_url()
    token = get_token()
    parsed = urllib.parse.urlparse(base)
    root = f"{parsed.scheme}://{parsed.netloc}"

    health_url = f"{root}/actuator/health"
    health_code, health_data = request_json("GET", health_url, timeout=10)
    result: dict[str, object] = {
        "apiBaseUrl": base,
        "healthUrl": health_url,
        "healthStatus": health_code,
        "health": health_data,
        "tokenConfigured": bool(token),
    }

    if token:
        me_code, me_data = request_json("GET", f"{base}/auth/me", token=token, timeout=10)
        result["authStatus"] = me_code
        result["auth"] = me_data

    print_json(result)
    return 0 if 200 <= health_code < 300 else 1


def cmd_login(args: argparse.Namespace) -> int:
    base = get_base_url()
    email = args.email or input("Email: ").strip()
    if not email:
        print("Error: email is required.", file=sys.stderr)
        return 1
    password = getpass.getpass("Password: ")
    if not password:
        print("Error: password is required.", file=sys.stderr)
        return 1

    code, data = request_json(
        "POST",
        f"{base}/auth/login",
        payload={"email": email, "password": password},
    )
    if code < 200 or code >= 300 or not isinstance(data, dict):
        print(f"Login failed (HTTP {code}):", file=sys.stderr)
        print_json(data)
        return 1

    access_token = data.get("accessToken") or data.get("token")
    if not access_token:
        print("Login response did not contain an accessToken.", file=sys.stderr)
        return 1

    print("Login successful. Export this token for subsequent CLI calls:")
    print(f"export CODEGUARD_TOKEN='{access_token}'")
    return 0


def cmd_scan_zip(args: argparse.Namespace) -> int:
    base = get_base_url()
    token = get_token()
    if not token:
        print("Error: CODEGUARD_TOKEN is not set. Run 'codeguard-cli.py login' first.", file=sys.stderr)
        return 1

    file_path = args.file
    if not os.path.isfile(file_path):
        print(f"Error: file not found: {file_path}", file=sys.stderr)
        return 1

    fields: dict[str, str] = {}
    if args.repo:
        fields["repositoryName"] = args.repo
    if args.org:
        fields["organizationId"] = args.org

    body, content_type = encode_multipart(fields, "file", file_path)
    code, data = request_json(
        "POST",
        f"{base}/uploads/repository",
        token=token,
        raw_body=body,
        content_type=content_type,
        timeout=180,
    )
    print_json(data)
    return 0 if 200 <= code < 300 else 1


def cmd_report(args: argparse.Namespace) -> int:
    base = get_base_url()
    token = get_token()
    if not token:
        print("Error: CODEGUARD_TOKEN is not set. Run 'codeguard-cli.py login' first.", file=sys.stderr)
        return 1

    fmt = args.format.lower()
    url = f"{base}/reviews/{urllib.parse.quote(args.review_id)}/report?format={urllib.parse.quote(fmt)}"
    accept = (
        "application/pdf"
        if fmt == "pdf"
        else "application/sarif+json"
        if fmt == "sarif"
        else "application/json"
    )
    req = urllib.request.Request(
        url,
        headers={"Authorization": f"Bearer {token}", "Accept": accept},
        method="GET",
    )
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            payload = resp.read()
    except urllib.error.HTTPError as exc:
        err_text = exc.read().decode("utf-8", errors="replace")
        print(f"Report download failed (HTTP {exc.code}): {err_text}", file=sys.stderr)
        return 1

    out_path = args.output
    out_dir = os.path.dirname(os.path.abspath(out_path))
    if out_dir and not os.path.exists(out_dir):
        os.makedirs(out_dir, exist_ok=True)

    with open(out_path, "wb") as fh:
        fh.write(payload)

    print(f"Saved {fmt.upper()} report ({len(payload)} bytes) to {out_path}")
    return 0


def cmd_ai_status(_args: argparse.Namespace) -> int:
    base = get_base_url()
    token = get_token()
    code, data = request_json("GET", f"{base}/ai/status", token=token, timeout=15)
    print_json(data)
    return 0 if 200 <= code < 300 else 1


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="codeguard-cli",
        description="CodeGuard AI local CLI (stdlib Python only).",
    )
    sub = parser.add_subparsers(dest="command", required=True)

    p_status = sub.add_parser("status", help="Check API health and auth status")
    p_status.set_defaults(func=cmd_status)

    p_login = sub.add_parser("login", help="Authenticate and print exportable CODEGUARD_TOKEN")
    p_login.add_argument("--email", help="Account email (prompted if omitted)")
    p_login.set_defaults(func=cmd_login)

    p_scan = sub.add_parser("scan-zip", help="Upload and scan a repository ZIP archive")
    p_scan.add_argument("file", help="Path to the .zip archive")
    p_scan.add_argument("--repo", help="Optional repository name")
    p_scan.add_argument("--org", help="Optional organization ID")
    p_scan.set_defaults(func=cmd_scan_zip)

    p_report = sub.add_parser("report", help="Download a review report (json, sarif, or pdf)")
    p_report.add_argument("review_id", help="Review UUID")
    p_report.add_argument(
        "--format",
        choices=["json", "sarif", "pdf"],
        required=True,
        help="Report format",
    )
    p_report.add_argument("-o", "--output", required=True, help="Output file path")
    p_report.set_defaults(func=cmd_report)

    p_ai = sub.add_parser("ai-status", help="Inspect live /api/v1/ai/status")
    p_ai.set_defaults(func=cmd_ai_status)

    return parser


def main() -> int:
    parser = build_parser()
    args = parser.parse_args()
    try:
        return int(args.func(args))
    except urllib.error.URLError as exc:
        print(f"Network error contacting {get_base_url()}: {exc.reason}", file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        print("\nAborted.", file=sys.stderr)
        return 130


if __name__ == "__main__":
    sys.exit(main())
