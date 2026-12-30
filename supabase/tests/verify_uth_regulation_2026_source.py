"""Verify persisted excerpts against the exact official PDF (no network access)."""
import argparse
import hashlib
import re
import subprocess
from pathlib import Path

SOURCE_SHA256 = "102f99bc1018e849a337aeb136987aceb55f21b9c98c0a0d3249e46272aa79e2"
MIGRATION = Path(__file__).resolve().parents[1] / "migrations/20261230133418_uth_regulation_2026_verified.sql"

def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pdf", type=Path)
    args = parser.parse_args()
    if hashlib.sha256(args.pdf.read_bytes()).hexdigest() != SOURCE_SHA256:
        raise SystemExit("PDF SHA-256 mismatch; do not certify changed source.")
    text = subprocess.check_output(["pdftotext", "-layout", str(args.pdf), "-"], text=True)
    pages = [" ".join(page.split()) for page in text.split("\f") if page.strip()]
    if len(pages) != 40:
        raise SystemExit(f"Expected 40 source pages, got {len(pages)}.")
    count = 0
    for line in MIGRATION.read_text().splitlines():
        if not line.lstrip().startswith("('uth-reg26-"):
            continue
        fields = [value.replace("''", "'") for value in re.findall(r"'((?:[^']|'')*)'", line)]
        row_id, _, _, section, excerpt = fields[:5]
        page = int(re.search(r"PDF tr\.(\d+)", section).group(1))
        if not 1 <= page <= 40 or excerpt not in pages[page - 1]:
            raise SystemExit(f"Source excerpt mismatch: {row_id}, PDF page {page}")
        count += 1
    if count != 43:
        raise SystemExit(f"Expected 43 reviewed excerpts, got {count}")
    print(f"PASS: SHA-256, 40 pages, {count}/{count} exact whitespace-normalized excerpts.")

if __name__ == "__main__":
    main()
