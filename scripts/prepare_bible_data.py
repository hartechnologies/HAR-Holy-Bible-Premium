#!/usr/bin/env python3
"""Fetch and validate the complete public-domain World English Bible text."""
import concurrent.futures
import json
import pathlib
import urllib.request

BASE = "https://raw.githubusercontent.com/sgeorge83/english-bible-data/main"
OUT = pathlib.Path("app/src/main/assets/bible.json")

def get_json(url):
    request = urllib.request.Request(url, headers={"User-Agent": "HAR-Holy-Bible-Premium/1.0"})
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.loads(response.read().decode("utf-8"))

books = get_json(f"{BASE}/books.json")
if not isinstance(books, list) or len(books) != 66:
    raise SystemExit("Source validation failed: expected exactly 66 books.")

def fetch_chapter(book_id, chapter_no):
    data = get_json(f"{BASE}/chapters/{book_id}/{chapter_no}.json")
    verses = data.get("verses")
    if not isinstance(verses, list) or not verses:
        raise ValueError(f"Missing verses in {book_id}/{chapter_no}")
    return book_id, chapter_no, [
        {"verse": int(v["verse"]), "text": str(v["text"])}
        for v in verses
    ]

normalized = [
    {"id": int(book["id"]), "name": str(book["name"]), "chapters": [None] * int(book["chapter_count"])}
    for book in books
]
jobs = [(int(book["id"]), chapter) for book in books for chapter in range(1, int(book["chapter_count"]) + 1)]

with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
    futures = [pool.submit(fetch_chapter, book_id, chapter) for book_id, chapter in jobs]
    for future in concurrent.futures.as_completed(futures):
        book_id, chapter_no, verses = future.result()
        normalized[book_id - 1]["chapters"][chapter_no - 1] = {
            "chapter": chapter_no,
            "verses": verses
        }

if any(chapter is None for book in normalized for chapter in book["chapters"]):
    raise SystemExit("Validation failed: incomplete chapter data.")

chapter_count = sum(len(book["chapters"]) for book in normalized)
verse_count = sum(len(ch["verses"]) for book in normalized for ch in book["chapters"])
if chapter_count != 1189 or verse_count != 31103:
    raise SystemExit(f"Unexpected dataset totals: {chapter_count} chapters, {verse_count} verses.")

OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(json.dumps({
    "translation": "World English Bible",
    "source": "https://github.com/sgeorge83/english-bible-data",
    "books": normalized
}, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
print(f"Validated {len(normalized)} books, {chapter_count} chapters and {verse_count} verses.")
print(f"Created {OUT} ({OUT.stat().st_size:,} bytes).")
