#!/usr/bin/env python3
"""
Merge Anar Dictionary (`anar_dict.db`) Uyghur vocabulary and multi-word
collocations / idioms / example sentences into Anar Keyboard's offline assets:

  1. app/src/main/assets/dict/ug.txt
     - Single-word UEY frequency dictionary (UTF-8, LF)
     - Preserves existing Uyghur-Corpus frequencies intact while adding ALL
       Uyghur words from `entries.ug`, `lexicon.word`, and `lexicon_variants.surface`.
  2. app/src/main/assets/dict/ug_phrases.txt
     - Compact bigram & trigram continuation table (UTF-8, LF) derived from
       deduplicated multi-word phrases, idioms, and sentences in `entries.ug`.
     - Format:
         B\t<w1>\t<next1>,<next2>,...
         T\t<w1> <w2>\t<next1>,<next2>,...
"""

from __future__ import annotations

import os
import re
import sqlite3
from collections import Counter, defaultdict

DEFAULT_DICT_DB = r"C:\Users\29736\.gemini\antigravity\scratch\anar-dictionary\scripts\.cache\anar_dict.db"
SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
REPO_ROOT = os.path.dirname(SCRIPT_DIR)
DICT_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "dict")
UG_TXT = os.path.join(DICT_DIR, "ug.txt")
PHRASES_TXT = os.path.join(DICT_DIR, "ug_phrases.txt")

# Strict standard Uyghur Arabic-script letters (UEY) — includes BOTH ي (U+064A, y) and ى (U+0649, i)!
UYGHUR_WORD_RE = re.compile(
    r"^[\u0626\u0627\u06D5\u0628\u067E\u062A\u062C\u0686\u062E\u062F"
    r"\u0631\u0632\u0698\u0633\u0634\u063A\u0641\u0642\u0643\u06AF"
    r"\u06AD\u0644\u0645\u0646\u06BE\u0648\u06C7\u06C6\u06C8\u06CB"
    r"\u06D0\u0649\u064A]{2,}$"
)

PUNCT_STRIP = "،,؛;؟?.!()（）«»\"'’ʼ—–-：:[]{}《》【】/\\|~`@#$%^&*+=<>0123456789\u200c\u200d\u200e\u200f"

# Note: NEVER merge ي (U+064A = y) with ى (U+0649 = i)! They are distinct Uyghur phonemes.
CHAR_NORMALIZE = str.maketrans({
    "\u06A9": "\u0643",  # ک -> ك
    "\u06CC": "\u0649",  # Persian ی -> Uyghur dotless ى
    "\u0647": "\u06D5",  # Arabic ه -> Uyghur ە (ae)
    "\u06C1": "\u06D5",  # Urdu ہ -> Uyghur ە
    "\u06C0": "\u06D5",  # ۀ -> ە
    "\u0623": "\u0626\u0627",  # أ -> ئا
    "\u0625": "\u0626\u0649",  # إ -> ئى
    "\u0622": "\u0626\u0627",  # آ -> ئا
})


def normalize_ug(text: str) -> str:
    return text.translate(CHAR_NORMALIZE).strip()


def tokenize_phrase(text: str) -> list[str]:
    norm = normalize_ug(text)
    out: list[str] = []
    for raw in norm.split():
        tok = raw.strip(PUNCT_STRIP)
        if tok and UYGHUR_WORD_RE.match(tok):
            out.append(tok)
    return out


def main() -> None:
    db_path = os.environ.get("ANAR_DICT_DB", DEFAULT_DICT_DB)
    if not os.path.isfile(db_path):
        raise FileNotFoundError(f"anar_dict.db not found at: {db_path}")

    # 1. Load existing Uyghur-Corpus frequencies intact
    existing: dict[str, int] = {}
    with open(UG_TXT, "r", encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\r\n")
            if not line:
                continue
            parts = line.split("\t")
            w = parts[0].strip()
            if not w:
                continue
            freq = int(parts[1]) if len(parts) > 1 and parts[1].isdigit() else 1
            existing[w] = max(existing.get(w, 0), freq)
    orig_count = len(existing)
    print(f"Loaded existing ug.txt: {orig_count:,} words")

    # 2. Extract words, bigrams, and trigrams from anar_dict.db
    conn = sqlite3.connect(db_path)
    cur = conn.cursor()

    dict_word_counts: Counter[str] = Counter()
    seen_phrases: set[str] = set()
    bigrams: dict[str, Counter[str]] = defaultdict(Counter)
    trigrams: dict[str, Counter[str]] = defaultdict(Counter)
    # Also track shortest phrase bonus per bigram/trigram so concise idioms rank high
    bigram_min_len: dict[tuple[str, str], int] = {}
    trigram_min_len: dict[tuple[str, str, str], int] = {}

    entry_rows = 0
    for (ug,) in cur.execute("SELECT ug FROM entries"):
        if not ug:
            continue
        entry_rows += 1
        tokens = tokenize_phrase(ug)
        if not tokens:
            continue
        for t in tokens:
            dict_word_counts[t] += 1
        if len(tokens) >= 2:
            key = " ".join(tokens)
            # Deduplicate identical Uyghur phrases across dir=0/dir=1 and repeated definitions
            if key in seen_phrases:
                continue
            seen_phrases.add(key)
            plen = len(tokens)
            for i in range(plen - 1):
                w1, w2 = tokens[i], tokens[i + 1]
                bigrams[w1][w2] += 1
                pair = (w1, w2)
                if pair not in bigram_min_len or plen < bigram_min_len[pair]:
                    bigram_min_len[pair] = plen
            for i in range(plen - 2):
                w1, w2, w3 = tokens[i], tokens[i + 1], tokens[i + 2]
                bg_key = f"{w1} {w2}"
                trigrams[bg_key][w3] += 1
                tri = (w1, w2, w3)
                if tri not in trigram_min_len or plen < trigram_min_len[tri]:
                    trigram_min_len[tri] = plen

    lex_words: set[str] = set()
    for (w,) in cur.execute("SELECT word FROM lexicon"):
        if not w:
            continue
        nw = normalize_ug(w).strip(PUNCT_STRIP)
        if nw and UYGHUR_WORD_RE.match(nw):
            lex_words.add(nw)

    var_words: set[str] = set()
    for (w,) in cur.execute("SELECT surface FROM lexicon_variants"):
        if not w:
            continue
        nw = normalize_ug(w).strip(PUNCT_STRIP)
        if nw and UYGHUR_WORD_RE.match(nw):
            var_words.add(nw)

    conn.close()
    print(
        f"Scanned {entry_rows:,} entries -> {len(seen_phrases):,} unique multi-word phrases, "
        f"{len(dict_word_counts):,} token words, {len(lex_words):,} lexicon lemmas, {len(var_words):,} variants"
    )

    # 3. Merge into unified ug.txt without displacing existing everyday corpus frequencies
    merged: dict[str, int] = dict(existing)
    all_dict_words = set(dict_word_counts.keys()) | lex_words | var_words
    added_new = 0
    for w in all_dict_words:
        cnt = dict_word_counts.get(w, 0)
        lex_bonus = 20 if w in lex_words else (5 if w in var_words else 0)
        if w in merged:
            # Small tie-breaker boost for verified dictionary base words (never overwrites corpus rank)
            if w in lex_words and merged[w] < 50:
                merged[w] += 10
        else:
            # Map dictionary occurrence count smoothly into [1..800] range so high-freq corpus words stay on top
            freq = max(1, min(800, cnt + lex_bonus))
            merged[w] = freq
            added_new += 1

    sorted_words = sorted(merged.items(), key=lambda kv: (-kv[1], kv[0]))
    with open(UG_TXT, "w", encoding="utf-8", newline="\n") as f:
        for w, freq in sorted_words:
            f.write(f"{w}\t{freq}\n")
    print(f"Wrote {UG_TXT}: {len(sorted_words):,} words (+{added_new:,} new), {os.path.getsize(UG_TXT):,} bytes")

    # 4. Build compact bigram + trigram continuation table (`ug_phrases.txt`)
    # Score each source word by total outgoing transitions and prioritize concise collocations.
    def bigram_rank_key(w1: str, w2: str, cnt: int) -> tuple[int, int, int, str]:
        min_l = bigram_min_len.get((w1, w2), 99)
        concise_bonus = 1 if min_l <= 3 else 0
        word_freq = merged.get(w2, 1)
        return (-cnt, -concise_bonus, -word_freq, w2)

    bigram_sources = sorted(
        bigrams.items(),
        key=lambda kv: (-sum(kv[1].values()), -merged.get(kv[0], 0), kv[0]),
    )
    selected_bigrams: list[tuple[str, list[str]]] = []
    for w1, next_counter in bigram_sources:
        if len(selected_bigrams) >= 42000:
            break
        ranked_next = sorted(
            next_counter.items(),
            key=lambda kv: bigram_rank_key(w1, kv[0], kv[1]),
        )
        top_next = [w2 for w2, _ in ranked_next[:8]]
        if top_next:
            selected_bigrams.append((w1, top_next))

    def trigram_rank_key(bg_key: str, w3: str, cnt: int) -> tuple[int, int, int, str]:
        w1, w2 = bg_key.split(" ", 1)
        min_l = trigram_min_len.get((w1, w2, w3), 99)
        concise_bonus = 1 if min_l <= 4 else 0
        word_freq = merged.get(w3, 1)
        return (-cnt, -concise_bonus, -word_freq, w3)

    trigram_sources = sorted(
        trigrams.items(),
        key=lambda kv: (-sum(kv[1].values()), -len(kv[1]), kv[0]),
    )
    selected_trigrams: list[tuple[str, list[str]]] = []
    for bg_key, next_counter in trigram_sources:
        if len(selected_trigrams) >= 35000:
            break
        # Keep either repeated trigrams OR concise high-value idioms/phrases (<= 5 words)
        total_cnt = sum(next_counter.values())
        w1, w2 = bg_key.split(" ", 1)
        best_min_len = min(trigram_min_len.get((w1, w2, w3), 99) for w3 in next_counter)
        if total_cnt < 2 and best_min_len > 5:
            continue
        ranked_next = sorted(
            next_counter.items(),
            key=lambda kv: trigram_rank_key(bg_key, kv[0], kv[1]),
        )
        top_next = [w3 for w3, _ in ranked_next[:5]]
        if top_next:
            selected_trigrams.append((bg_key, top_next))

    with open(PHRASES_TXT, "w", encoding="utf-8", newline="\n") as f:
        for w1, nexts in selected_bigrams:
            f.write(f"B\t{w1}\t{','.join(nexts)}\n")
        for bg_key, nexts in selected_trigrams:
            f.write(f"T\t{bg_key}\t{','.join(nexts)}\n")

    print(
        f"Wrote {PHRASES_TXT}: {len(selected_bigrams):,} bigram rows + "
        f"{len(selected_trigrams):,} trigram rows = {len(selected_bigrams) + len(selected_trigrams):,} rules, "
        f"{os.path.getsize(PHRASES_TXT):,} bytes"
    )

    # 5. Sanity-check well-known words & phrases
    bg_map = {k: v for k, v in selected_bigrams}
    tg_map = {k: v for k, v in selected_trigrams}
    for probe in ("سۇ", "ئانار", "قول", "دەم", "بەش", "ئانا"):
        print(f"  word '{probe}' freq={merged.get(probe)} | next={bg_map.get(probe, [])[:5]}")
    for tri_probe in ("بەش ئاناسىرنىڭ", "قول قويۇش", "ياخشى كۆرمەك"):
        print(f"  tri  '{tri_probe}' -> {tg_map.get(tri_probe, [])}")


if __name__ == "__main__":
    main()
