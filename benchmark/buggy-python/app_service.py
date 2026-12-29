"""
Intentionally flawed benchmark fixture for CodeGuard AI static analysis evaluation.
DO NOT use in production. Contains no real credentials.
"""

import pickle
import sqlite3
import subprocess
import yaml

# Benchmark flaw: hardcoded placeholder token
API_TOKEN = "DEMO_PLACEHOLDER_TOKEN_NOT_REAL_987654"


def evaluate_expression(expr: str):
    # Benchmark flaw: unsafe eval on untrusted input
    return eval(expr)


def run_report_command(report_name: str) -> str:
    # Benchmark flaw: shell=True with interpolated input
    result = subprocess.run(
        f"echo generating {report_name}",
        shell=True,
        capture_output=True,
        text=True,
    )
    return result.stdout


def load_cached_state(blob: bytes):
    # Benchmark flaw: unsafe pickle deserialization
    return pickle.loads(blob)


def parse_config(raw_yaml: str):
    # Benchmark flaw: unsafe yaml.load without SafeLoader
    return yaml.load(raw_yaml, Loader=yaml.Loader)


def find_user(db_path: str, username: str):
    # Benchmark flaw: SQL string formatting with untrusted input
    conn = sqlite3.connect(db_path)
    cursor = conn.cursor()
    query = f"SELECT id, email FROM users WHERE username = '{username}'"
    cursor.execute(query)
    return cursor.fetchall()
