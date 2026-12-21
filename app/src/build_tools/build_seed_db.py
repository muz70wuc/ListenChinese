#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
build_seed_db.py – erzeugt seed.db (Room-kompatibel) aus CC-CEDICT + Tatoeba (cmn/eng).

Eingaben
  --cedict   cedict_ts.u8 (Standardformat, auch .gz)
  --tatoeba  TSV mit Chinesisch/Englisch-Paaren. Auto-Erkennung pro Zeile:
             "id<TAB>cmn<TAB>id<TAB>eng" (Tatoeba-Export) oder "eng<TAB>cmn<TAB>attrib" (cmn.txt).

Room-Hinweis
  * Ohne --room-schema nutzt das Skript eingebaute CREATE-Statements, die exakt dem Room-Export
    (Version 1) entsprechen, und legt KEINE room_master_table an. Room erkennt das als
    vorbefülltes DB-File, validiert das Schema selbst (TableInfo/Indizes/FKs) und schreibt
    danach die Identity-Hash-Zeile. Das ist der sauberste Weg.
  * Mit --room-schema app/schemas/<pkg>.AppDatabase/1.json werden createSql, Version und
    identityHash 1:1 aus dem von Room exportierten JSON übernommen (inkl. room_master_table).
    Das ist die sicherste Variante, falls du die Entities später änderst.
  * PRAGMA user_version wird gesetzt (Room verlangt: = @Database(version)).
  * Datei landet in app/src/main/assets/seed.db.

Konventionen
  * sentences.length   = Anzahl chinesischer Zeichen (ohne Satzzeichen)
  * sentences.unknownCount = Anzahl verschiedener Wörter des Satzes mit status 'UNKNOWN'
  * words.id == frequencyRank (1 = häufigstes Wort im Satz-Pool; Zählung = Token-Vorkommen)
  * --known-top N setzt die N häufigsten Wörter auf LEARNING (zählen nicht als unbekannt)
"""
import argparse
import gzip
import json
import re
import sqlite3
import sys
from collections import Counter
from pathlib import Path

HAN_RE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff]")
PUNCT = "，。？！、；：“”‘’…—,.?!;:"
PUNCT_RUN_RE = re.compile("([" + re.escape(PUNCT) + "]+)")
PUNCT_ASCII = {"，": ",", "。": ".", "？": "?", "！": "!", "、": ",", "；": ";", "：": ":",
               "“": '"', "”": '"', "‘": "'", "’": "'", "…": "...", "—": "-"}

LINE_RE = re.compile(r"^(\S+)\s+(\S+)\s+\[([^\]]*)\]\s+/(.*)/\s*$")
REF_RE = re.compile(r"^(?:\w+ )?(?:variant of|see |abbr\. for|also written|used in|surname|old variant of|erhua variant)", re.I)
SKIP_GLOSS = re.compile(r"^(?:CL:|see |see also |also pr\.|also written|variant of|old variant of|erhua variant|used in |abbr\. for|Taiwan pr\.)", re.I)
NOT_ADV = {"family", "fly", "july", "ugly", "belly", "jelly", "lily", "holy", "italy", "reply",
           "supply", "rally", "ally", "bully", "butterfly"}

# ----------------------------------------------------------------------------------------------
# Room-Schema (Version 1) – identisch zum Room-Export der Entities
# ----------------------------------------------------------------------------------------------
BUILTIN_DDL = [
    "CREATE TABLE IF NOT EXISTS `words` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
    "`hanzi` TEXT NOT NULL, `pinyin` TEXT NOT NULL, `translation` TEXT NOT NULL, "
    "`status` TEXT NOT NULL, `seenCount` INTEGER NOT NULL, `correctCount` INTEGER NOT NULL, "
    "`wrongCount` INTEGER NOT NULL, `frequencyRank` INTEGER NOT NULL, `posTag` TEXT NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_words_hanzi` ON `words` (`hanzi`)",
    "CREATE TABLE IF NOT EXISTS `sentences` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
    "`hanzi` TEXT NOT NULL, `pinyin` TEXT NOT NULL, `translation` TEXT NOT NULL, "
    "`unknownCount` INTEGER NOT NULL, `length` INTEGER NOT NULL, "
    "`lastPracticedAt` INTEGER NOT NULL DEFAULT 0)",
    "CREATE INDEX IF NOT EXISTS `index_sentences_unknownCount_lastPracticedAt` "
    "ON `sentences` (`unknownCount`, `lastPracticedAt`)",
    "CREATE TABLE IF NOT EXISTS `sentence_words` (`sentenceId` INTEGER NOT NULL, "
    "`wordId` INTEGER NOT NULL, PRIMARY KEY(`sentenceId`, `wordId`), "
    "FOREIGN KEY(`sentenceId`) REFERENCES `sentences`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , "
    "FOREIGN KEY(`wordId`) REFERENCES `words`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_sentence_words_wordId` ON `sentence_words` (`wordId`)",
]


def schema_from_json(path):
    db = json.loads(Path(path).read_text(encoding="utf-8"))["database"]
    stmts = []
    for e in db["entities"]:
        stmts.append(e["createSql"].replace("${TABLE_NAME}", e["tableName"]))
        for ix in e.get("indices", []):
            stmts.append(ix["createSql"].replace("${TABLE_NAME}", e["tableName"]))
    return stmts, db["identityHash"], int(db["version"])


def create_schema(con, schema_json, default_version):
    if schema_json:
        stmts, identity, version = schema_from_json(schema_json)
    else:
        stmts, identity, version = BUILTIN_DDL, None, default_version
    for s in stmts:
        con.execute(s)
    if identity:
        con.execute("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        con.execute("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, ?)", (identity,))
    return version


# ----------------------------------------------------------------------------------------------
# Pinyin (CC-CEDICT-Ziffern -> Tonzeichen)
# ----------------------------------------------------------------------------------------------
TONES = {"a": "āáǎà", "e": "ēéěè", "i": "īíǐì", "o": "ōóǒò", "u": "ūúǔù", "ü": "ǖǘǚǜ"}
SYL_RE = re.compile(r"^([A-Za-z:ü]+?)([1-5])$")


def syllable(s):
    m = SYL_RE.match(s)
    if not m:
        return s
    base = m.group(1).replace("u:", "ü").replace("U:", "Ü")
    tone = int(m.group(2))
    if tone == 5:
        return base
    low = base.lower()
    if "a" in low:
        i = low.index("a")
    elif "e" in low:
        i = low.index("e")
    elif "ou" in low:
        i = low.index("o")
    else:
        idx = [k for k, c in enumerate(low) if c in TONES]
        if not idx:
            return base
        i = idx[-1]
    ch = TONES[low[i]][tone - 1]
    if base[i].isupper():
        ch = ch.upper()
    return base[:i] + ch + base[i + 1:]


def numeric_to_tone(p):
    return " ".join(syllable(s) for s in p.split())


# ----------------------------------------------------------------------------------------------
# POS-Heuristik (CC-CEDICT hat keine Wortarten)
# ----------------------------------------------------------------------------------------------
OVERRIDES = {}


def _add(tag, words):
    for w in words.split():
        OVERRIDES[w] = tag


_add("PRON", "我 你 他 她 它 您 我们 你们 他们 她们 它们 咱们 自己 大家 这 那 这个 那个 这些 那些 "
             "这里 那里 这儿 那儿 谁 什么 哪 哪里 哪儿 哪个 怎么 怎样 多少 几")
_add("PREP", "在 从 对 把 被 给 向 往 跟 为 为了 关于 按照 离 比 用 除了 朝 当")
_add("CONJ", "和 与 或 或者 但 但是 可是 而 而且 因为 所以 如果 虽然 并且 不过 然后 还是 要是 只要 即使 不但 那么")
_add("ADV", "不 没 很 都 也 还 就 才 又 再 已经 非常 太 最 更 真 正在 常常 经常 总是 一起 只 刚 刚才 马上 "
            "一定 可能 大概 特别 十分 比较 几乎 完全 突然 终于 曾经 永远 从来 忽然 一直 先 别 只是 简直 当然 其实 一共 互相 也许")
_add("NUM", "零 一 二 两 三 四 五 六 七 八 九 十 百 千 万 亿 半")
_add("PART", "的 了 着 吗 呢 吧 啊 呀 啦 嘛 哦 哇 么")
_add("VERB", "是 会 能 能够 可以 应该 必须 需要")
_add("ADJ", "好 大 小 多 少 高 矮 长 短 新 旧 老 年轻 快 慢 早 晚 对 错 难 容易 漂亮 忙 累 饿 渴 热 冷 贵 "
            "便宜 远 近 好吃 高兴 开心 重要 好看 干净 脏 胖 瘦 白 黑 红 美 美丽 聪明 有名 安静 简单 复杂 "
            "危险 安全 健康 方便 舒服 认真 重 轻 深 浅 宽 窄 满 空")


def good_glosses(defs):
    return [d for d in defs if not SKIP_GLOSS.match(d)] or defs


def gloss_text(defs):
    return "; ".join(good_glosses(defs)[:3])[:120]


def pos_tag(simp, defs):
    if simp in OVERRIDES:
        return OVERRIDES[simp]
    good = good_glosses(defs)
    g0 = good[0].lower().strip()
    if any(re.search(r"classifier for|^classifier|measure word", d, re.I) for d in good):
        return "MEASURE"
    if re.match(r"^\(.*(particle|marker)", g0):
        return "PART"
    if g0.startswith("to "):
        return "VERB"
    if re.fullmatch(r"[a-z]+ly", g0) and g0 not in NOT_ADV:
        return "ADV"
    if re.fullmatch(r"[a-z]+(?:ful|ous|able|ible|less|ical)", g0):
        return "ADJ"
    return "NOUN"


# ----------------------------------------------------------------------------------------------
# Einlesen
# ----------------------------------------------------------------------------------------------
def open_text(path):
    p = str(path)
    if p.endswith(".gz"):
        return gzip.open(p, "rt", encoding="utf-8-sig", errors="replace")
    return open(p, encoding="utf-8-sig", errors="replace")


def is_reference(defs):
    return all(REF_RE.match(d) for d in defs)


def load_cedict(path, max_word_len):
    raw, simp_chars, trad_chars = {}, set(), set()
    with open_text(path) as f:
        for line in f:
            if line.startswith("#"):
                continue
            m = LINE_RE.match(line.strip())
            if not m:
                continue
            trad, simp, pin, defs = m.groups()
            simp_chars.update(simp)
            trad_chars.update(trad)
            if len(simp) > max_word_len or not all(HAN_RE.match(c) for c in simp):
                continue
            raw.setdefault(simp, []).append((pin, [d for d in defs.split("/") if d]))
    lex = {}
    for simp, entries in raw.items():
        # bevorzugt: keine reinen Verweis-/Variantenzeilen, keine Eigennamen (Großschreibung)
        lex[simp] = min(entries, key=lambda e: (is_reference(e[1]), e[0][:1].isupper()))
    return lex, trad_chars - simp_chars


def iter_tatoeba(path):
    with open_text(path) as f:
        for line in f:
            parts = line.rstrip("\r\n").split("\t")
            if len(parts) < 2:
                continue
            zh = next((p for p in parts if HAN_RE.search(p)), None)
            en = next((p.strip() for p in parts
                       if p.strip() and not HAN_RE.search(p) and re.search(r"[A-Za-z]", p)), None)
            if zh and en:
                yield zh.strip(), en


# ----------------------------------------------------------------------------------------------
# Tokenisierung
# ----------------------------------------------------------------------------------------------
def segment_run(run, lex, max_len):
    """Wörterbuch-Segmentierung per DP: wenigste Tokens, dann wenigste Einzelzeichen,
    bei Gleichstand das längere erste Wort (Longest-Match-Präferenz). None = nicht abdeckbar."""
    n = len(run)
    best = [None] * (n + 1)
    best[n] = (0, 0, [])
    for i in range(n - 1, -1, -1):
        cand = None
        for j in range(min(n, i + max_len), i, -1):  # lang -> kurz
            w = run[i:j]
            if w in lex and best[j] is not None:
                nt, ns, seq = best[j]
                key = (nt + 1, ns + (1 if j - i == 1 else 0))
                if cand is None or key < cand[:2]:
                    cand = (key[0], key[1], [w] + seq)
        best[i] = cand
    return best[0][2] if best[0] else None


def segment_run_jieba(run, lex, max_len, jieba):
    out = []
    for tok in jieba.lcut(run, HMM=False):
        if tok in lex:
            out.append(tok)
        else:
            sub = segment_run(tok, lex, max_len)
            if sub is None:
                return None
            out.extend(sub)
    return out


def tokenize(zh, seg):
    """-> Liste von ('W', wort) / ('P', satzzeichen) oder None."""
    pieces = []
    for part in PUNCT_RUN_RE.split(zh):
        if not part:
            continue
        if all(c in PUNCT for c in part):
            pieces.append(("P", part))
        else:
            toks = seg(part)
            if toks is None:
                return None
            pieces.extend(("W", t) for t in toks)
    return pieces


def sentence_pinyin(pieces, word_pinyin, py):
    parts = []
    for kind, text in pieces:
        if kind == "P":
            p = "".join(PUNCT_ASCII.get(c, c) for c in text)
            if parts:
                parts[-1] += p
            else:
                parts.append(p)
        else:
            parts.append(" ".join(py(text)) if py else word_pinyin(text))
    return " ".join(parts)


# ----------------------------------------------------------------------------------------------
# Main
# ----------------------------------------------------------------------------------------------
def main():
    ap = argparse.ArgumentParser(description="Erzeugt seed.db für die Room-App.")
    ap.add_argument("--cedict", required=True)
    ap.add_argument("--tatoeba", required=True)
    ap.add_argument("--out", default="seed.db")
    ap.add_argument("--min-len", type=int, default=4, help="min. Anzahl chinesischer Zeichen")
    ap.add_argument("--max-len", type=int, default=15, help="max. Anzahl chinesischer Zeichen")
    ap.add_argument("--max-word-len", type=int, default=8)
    ap.add_argument("--max-sentences", type=int, default=0, help="0 = unbegrenzt")
    ap.add_argument("--tokenizer", choices=["longest", "jieba"], default="longest")
    ap.add_argument("--pypinyin", action="store_true",
                    help="Satz-Pinyin kontextsensitiv per pypinyin (optional installiert)")
    ap.add_argument("--known-top", type=int, default=0,
                    help="die N häufigsten Wörter starten als LEARNING statt UNKNOWN")
    ap.add_argument("--room-schema", default=None, help="Pfad zu app/schemas/.../1.json")
    ap.add_argument("--db-version", type=int, default=1)
    args = ap.parse_args()

    print("Lade CC-CEDICT …", file=sys.stderr)
    lex, trad_only = load_cedict(args.cedict, args.max_word_len)
    print(f"  {len(lex):,} Wörterbucheinträge", file=sys.stderr)

    if args.tokenizer == "jieba":
        import jieba  # noqa
        seg = lambda run: segment_run_jieba(run, lex, args.max_word_len, jieba)
    else:
        seg = lambda run: segment_run(run, lex, args.max_word_len)

    py = None
    if args.pypinyin:
        from pypinyin import lazy_pinyin, Style
        py = lambda t: lazy_pinyin(t, style=Style.TONE)

    stats = Counter()
    seen, kept, freq = set(), [], Counter()
    print("Verarbeite Tatoeba …", file=sys.stderr)
    for zh, en in iter_tatoeba(args.tatoeba):
        stats["gelesen"] += 1
        zh = re.sub(r"\s+", "", zh)
        if not zh or zh in seen:
            stats["duplikat/leer"] += 1
            continue
        if not all(HAN_RE.match(c) or c in PUNCT for c in zh):
            stats["fremde Zeichen"] += 1
            continue
        han = len(HAN_RE.findall(zh))
        if not (args.min_len <= han <= args.max_len):
            stats["länge"] += 1
            continue
        if any(c in trad_only for c in zh):
            stats["traditionell"] += 1
            continue
        pieces = tokenize(zh, seg)
        if pieces is None:
            stats["nicht im Wörterbuch"] += 1
            continue
        seen.add(zh)
        kept.append((zh, en, pieces, han))
        freq.update(t for k, t in pieces if k == "W")
        if args.max_sentences and len(kept) >= args.max_sentences:
            break
    if not kept:
        sys.exit("Keine Sätze übernommen – Eingabedateien/Filter prüfen.")

    # Frequenz-Rang: häufigstes Wort = 1; deterministisch bei Gleichstand
    ordered = sorted(freq.items(), key=lambda kv: (-kv[1], kv[0]))
    rank = {w: i for i, (w, _) in enumerate(ordered, 1)}

    desc_cache = {}

    def describe(w):
        if w not in desc_cache:
            pin, defs = lex[w]
            desc_cache[w] = (numeric_to_tone(pin), gloss_text(defs), pos_tag(w, defs))
        return desc_cache[w]

    out = Path(args.out)
    out.unlink(missing_ok=True)
    con = sqlite3.connect(out)
    con.execute("PRAGMA foreign_keys=ON")
    version = create_schema(con, args.room_schema, args.db_version)

    word_rows = []
    for w, _ in ordered:
        r = rank[w]
        pin, tr, pos = describe(w)
        status = "LEARNING" if r <= args.known_top else "UNKNOWN"
        word_rows.append((r, w, pin, tr, status, 0, 0, 0, r, pos))
    con.executemany(
        "INSERT INTO words (id, hanzi, pinyin, translation, status, seenCount, correctCount, "
        "wrongCount, frequencyRank, posTag) VALUES (?,?,?,?,?,?,?,?,?,?)", word_rows)

    sentence_rows, link_rows, hist = [], [], Counter()
    for sid, (zh, en, pieces, han) in enumerate(kept, 1):
        words = sorted({rank[t] for k, t in pieces if k == "W"})
        unknown = sum(1 for wid in words if wid > args.known_top)
        hist[min(unknown, 2)] += 1
        pin = sentence_pinyin(pieces, lambda t: describe(t)[0], py)
        sentence_rows.append((sid, zh, pin, en, unknown, han, 0))
        link_rows.extend((sid, wid) for wid in words)
    con.executemany(
        "INSERT INTO sentences (id, hanzi, pinyin, translation, unknownCount, length, lastPracticedAt) "
        "VALUES (?,?,?,?,?,?,?)", sentence_rows)
    con.executemany("INSERT INTO sentence_words (sentenceId, wordId) VALUES (?,?)", link_rows)
    con.commit()

    bad = con.execute("PRAGMA foreign_key_check").fetchall()
    if bad:
        sys.exit(f"FK-Verletzungen: {bad[:5]}")
    con.execute(f"PRAGMA user_version = {int(version)}")
    con.execute("PRAGMA journal_mode = DELETE")
    con.commit()
    con.execute("VACUUM")
    con.close()

    print(f"\nFertig: {out}  ({out.stat().st_size / 1e6:.1f} MB, user_version={version})")
    print(f"  Wörter: {len(word_rows):,}   Sätze: {len(sentence_rows):,}   Verknüpfungen: {len(link_rows):,}")
    print(f"  Sätze nach unknownCount: 0 → {hist[0]:,} | 1 → {hist[1]:,} | ≥2 → {hist[2]:,}")
    print("  Verworfen:", ", ".join(f"{k}={v:,}" for k, v in stats.items() if k != "gelesen"))


if __name__ == "__main__":
    main()