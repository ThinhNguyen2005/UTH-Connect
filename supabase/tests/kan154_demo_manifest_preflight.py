#!/usr/bin/env python3
"""Offline manifest preflight for KAN-154. Not a substitute for Supabase E2E."""
import json
import pathlib
import sys
from collections import Counter

def audit(data):
    errors, blockers = [], []
    books, houses = data.get("books", []), data.get("housing", [])
    if len(books) != 10: errors.append("Expected 10 books")
    if len(houses) != 8: errors.append("Expected 8 housing posts")
    if Counter(b.get("status") for b in books) != Counter({"AVAILABLE": 8, "SOLD": 2}): errors.append("Book statuses must be 8 AVAILABLE / 2 SOLD")
    if Counter(h.get("expected_status") for h in houses) != Counter({"OPEN": 6, "PENDING": 2}): errors.append("Housing statuses must be 6 OPEN / 2 PENDING")
    if {b.get("deal_type") for b in books} != {"SALE", "EXCHANGE"}: errors.append("SALE and EXCHANGE are required")
    if {h.get("region") for h in houses} != {"Bình Thạnh", "Quận 12", "TP. Thủ Đức"}: errors.append("Three UTH regions are required")
    ids = [x.get("demo_ref") for x in books + houses]
    if len(ids) != len(set(ids)): errors.append("Duplicate demo_ref")
    bad = ["ygjj", "cs1 uth", "lorem ipsum", "thích trọng nghĩa"]
    for b in books:
        tag = b.get("demo_ref", "book?")
        if any(s in (b.get("title", "") + b.get("description", "")).lower() for s in bad): errors.append(tag + ": prohibited content")
        if b.get("deal_type") == "EXCHANGE" and b.get("price_vnd") is not None: errors.append(tag + ": EXCHANGE requires null price")
        if b.get("deal_type") == "SALE" and not 35000 <= (b.get("price_vnd") or 0) <= 150000: errors.append(tag + ": SALE price out of range")
        if not b.get("owner_user_id") or not b.get("contact") or not b.get("seller_name"): blockers.append(tag + ": owner/contact missing")
        if b.get("course_code_verified") is not True: blockers.append(tag + ": course/book edition unverified")
        if not 1 <= len(b.get("image_paths", [])) <= 2: blockers.append(tag + ": needs 1-2 real book photos")
    for h in houses:
        tag = h.get("demo_ref", "housing?")
        if any(s in (h.get("title", "") + h.get("description", "")).lower() for s in bad): errors.append(tag + ": prohibited content")
        if not 1200000 <= (h.get("monthly_rent_vnd") or 0) <= 3500000: errors.append(tag + ": housing rent out of range")
        for field in ["owner_user_id", "contact_phone", "campus", "address_label", "deposit_vnd", "electricity_price", "water_price", "area_m2", "available_slots", "schedule_note", "latitude", "longitude"]:
            if h.get(field) is None: blockers.append(tag + ": missing " + field)
        if not 2 <= len(h.get("images", [])) <= 3: blockers.append(tag + ": needs 2-3 actual room photos")
    return errors, blockers

if __name__ == "__main__":
    path = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(__file__).resolve().parents[2] / "docs/demo-data/kan154-dataset-draft.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    errors, blockers = audit(data)
    print(f"KAN-154 preflight: books={len(data.get('books', []))} housing={len(data.get('housing', []))} structural_errors={len(errors)} missing_evidence={len(blockers)}")
    for problem in errors: print("ERROR:", problem)
    for problem in blockers: print("BLOCKED:", problem)
    if errors: sys.exit(2)
    if blockers: sys.exit(1)
    print("Manifest metadata passed; verify DB/Storage/UI separately.")
