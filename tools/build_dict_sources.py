#!/usr/bin/env python3
"""把外部词库的原始档整理成 `build/dict-src/*.tsv`。

为什么不把这些逻辑留在 Kotlin：WordNet 的 `data.*`、新华字典的 JSON 都是
「一次性、在开发机上跑」的格式转换，放进 App 只会多一堆永远不会在手机上执行的代码。
这里转成和 `DictionaryParser` 一致的 TSV，剩下的交给 `DictionaryAssetBuilderTest`
编成词库包。

前置数据（放在 `build/dict-src/`，全部不进版控）::

    # 英漢主詞庫與轉換工具（OpenCC 僅在編詞庫時使用）
    python -m pip install OpenCC==1.4.2
    curl -fL -o ecdict.csv https://raw.githubusercontent.com/skywind3000/ECDICT/39cfb9672c0906b63569e0453c2e6abfb9ab182a/ecdict.csv
    curl -fL https://www.mdbg.net/chinese/export/cedict/cedict_1_0_ts_utf-8_mdbg.txt.gz | gzip -dc > cedict.txt
    mkdir -p ../sd-real
    curl -fL https://download.freedict.org/dictionaries/eng-zho/2024.10.10/freedict-eng-zho-2024.10.10.stardict.tar.xz | tar -xJ -C ../sd-real

    # WordNet 3.0（Princeton，WordNet License）
    curl -L -o wordnet.zip https://raw.githubusercontent.com/nltk/nltk_data/gh-pages/packages/corpora/wordnet.zip
    unzip -o wordnet.zip -d wordnet            # 解出 wordnet/wordnet/data.*

    # 新华字典（pwxcoo/chinese-xinhua，MIT；UTF-8，夹杂个别坏字节）
    curl -L -o xinhua-ci.csv    https://raw.githubusercontent.com/pwxcoo/chinese-xinhua/master/data/ci.csv
    curl -L -o xinhua-word.json https://raw.githubusercontent.com/pwxcoo/chinese-xinhua/master/data/word.json

    # 现代汉语词典（mapull/chinese-dictionary，MIT；63.8MB，jsDelivr 挡 20MB 以上的文件，
    # 只能走 raw.githubusercontent，且经常断流——建议分段下载后 cat 起来）
    curl -L -o mapull-word.json https://raw.githubusercontent.com/mapull/chinese-dictionary/e804ada333b68afddfdccbe8dcc938a72da157a7/word/word.json

    # CC-CEDICT / CFDICT（已经在仓库流程里用过）
    #   cedict.txt、cfdict.u8

只更新英漢時，準備上述英漢來源和 mapull-word.json，再從專案根目錄執行::

    python tools/build_dict_sources.py en-zh
    BUILD_DICTS=en-zh ./gradlew :app:testDebugUnitTest --tests "com.yuzlyn.mdeditor.data.dictionary.DictionaryAssetBuilderTest" --rerun

更新全部詞庫::

    python tools/build_dict_sources.py
    BUILD_DICTS=1 ./gradlew :app:testDebugUnitTest --rerun \
      --tests "com.yuzlyn.mdeditor.data.dictionary.DictionaryAssetBuilderTest"
"""

import collections
import csv
import io
import json
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
SRC = os.path.join(ROOT, "build", "dict-src")

# 单条释义的上限。词库是拿来查的，一条几千字只会把词库包撑大；
# 与 Kotlin 端 `DictionaryParser` 的 400 字上限保持一致。
MAX_DEF = 400
# 同一词头最多留几个义项。WordNet 的 run 有几十个 synset，全留会淹掉词库。
MAX_SENSES = 3


def write_tsv(name, rows, *, multiline=False):
    path = os.path.join(SRC, name)
    seen = set()
    written = 0
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        for head, definition in rows:
            head = head.strip()
            if multiline:
                # DictionaryParser 會把字面上的 \n 還原成換行，保留完整詞性和原形。
                definition = definition.replace('\n', r'\n')
            else:
                definition = " ".join(definition.split())[:MAX_DEF]
            if not head or not definition:
                continue
            key = (head, definition)
            if key in seen:
                continue
            seen.add(key)
            f.write(head + "\t" + definition + "\n")
            written += 1
    print(f"{name}: {written} entries, {os.path.getsize(path) / 1048576:.1f} MB")


# ── 英英：WordNet 3.0 ────────────────────────────────────────────────

POS = {"data.noun": "n.", "data.verb": "v.", "data.adj": "adj.", "data.adv": "adv."}


def wordnet_rows():
    """一个 synset 一条释义，词头是它的每个 lemma。

    WordNet 的 `data.*` 每行是「synset 元数据 | 释义」，元数据里第 4 个字段是
    lemma 个数（十六进制），之后两两一组是 (词, lex_id)。词里的 `_` 是空格。
    """
    senses = collections.defaultdict(list)
    for filename, pos in POS.items():
        path = os.path.join(SRC, "wordnet", "wordnet", filename)
        if not os.path.isfile(path):
            raise SystemExit(f"缺少 {path}")
        with open(path, encoding="utf-8", errors="replace") as f:
            for line in f:
                if line.startswith("  ") or "|" not in line:
                    continue
                head, gloss = line.split("|", 1)
                parts = head.split()
                if len(parts) < 5:
                    continue
                try:
                    count = int(parts[3], 16)
                except ValueError:
                    continue
                lemmas = []
                for i in range(count):
                    index = 4 + i * 2
                    if index >= len(parts):
                        break
                    lemmas.append(parts[index].replace("_", " "))
                if not lemmas:
                    continue
                definition = gloss.strip().rstrip(";").strip()
                if not definition:
                    continue
                if len(lemmas) > 1:
                    others = ", ".join(sorted(set(lemmas))[:8])
                    definition = f"{definition} ({others})"
                definition = f"[{pos}] {definition}"
                for lemma in lemmas:
                    if len(senses[lemma]) < MAX_SENSES:
                        senses[lemma].append(definition)
    for word in sorted(senses):
        for definition in senses[word]:
            yield word, definition


# ── 拼音 → 注音 ──────────────────────────────────────────────────────
#
# 汉语词典的释义来自简体资料，只有拼音；这个 App 的读者习惯注音（ㄅㄆㄇ）。
# 拼音与注音都是标音符号，转换是逐音节的确定映射，不需要额外的语音资料。
# 声调：一声不标、二声 ˊ、三声 ˇ、四声 ˋ、轻声 ˙（写在音节**前面**，这是注音的惯例）。

TONE_MARKS = {
    "ā": ("a", 1), "á": ("a", 2), "ǎ": ("a", 3), "à": ("a", 4),
    "ē": ("e", 1), "é": ("e", 2), "ě": ("e", 3), "è": ("e", 4),
    "ī": ("i", 1), "í": ("i", 2), "ǐ": ("i", 3), "ì": ("i", 4),
    "ō": ("o", 1), "ó": ("o", 2), "ǒ": ("o", 3), "ò": ("o", 4),
    "ū": ("u", 1), "ú": ("u", 2), "ǔ": ("u", 3), "ù": ("u", 4),
    "ǖ": ("ü", 1), "ǘ": ("ü", 2), "ǚ": ("ü", 3), "ǜ": ("ü", 4),
}
INITIALS = ("zh", "ch", "sh", "b", "p", "m", "f", "d", "t", "n", "l",
            "g", "k", "h", "j", "q", "x", "r", "z", "c", "s")
INITIAL_MAP = {
    "zh": "ㄓ", "ch": "ㄔ", "sh": "ㄕ", "b": "ㄅ", "p": "ㄆ", "m": "ㄇ", "f": "ㄈ",
    "d": "ㄉ", "t": "ㄊ", "n": "ㄋ", "l": "ㄌ", "g": "ㄍ", "k": "ㄎ", "h": "ㄏ",
    "j": "ㄐ", "q": "ㄑ", "x": "ㄒ", "r": "ㄖ", "z": "ㄗ", "c": "ㄘ", "s": "ㄙ",
}
FINALS = {
    "": "", "a": "ㄚ", "o": "ㄛ", "e": "ㄜ", "ê": "ㄝ", "ai": "ㄞ", "ei": "ㄟ",
    "ao": "ㄠ", "ou": "ㄡ", "an": "ㄢ", "en": "ㄣ", "ang": "ㄤ", "eng": "ㄥ",
    "er": "ㄦ", "i": "ㄧ", "ia": "ㄧㄚ", "ie": "ㄧㄝ", "iao": "ㄧㄠ", "iou": "ㄧㄡ",
    "ian": "ㄧㄢ", "in": "ㄧㄣ", "iang": "ㄧㄤ", "ing": "ㄧㄥ", "iong": "ㄩㄥ",
    "u": "ㄨ", "ua": "ㄨㄚ", "uo": "ㄨㄛ", "uai": "ㄨㄞ", "uei": "ㄨㄟ",
    "uan": "ㄨㄢ", "uen": "ㄨㄣ", "uang": "ㄨㄤ", "ueng": "ㄨㄥ", "ong": "ㄨㄥ",
    "ü": "ㄩ", "üe": "ㄩㄝ", "üan": "ㄩㄢ", "ün": "ㄩㄣ",
}
TONE_MARK = {1: "", 2: "ˊ", 3: "ˇ", 4: "ˋ"}


def zhuyin_syllable(raw):
    """單一音節。回傳空字串代表認不出來（寧可不標，也不要標錯）。"""
    # 新華字典的資料裡「ɡ」是 U+0261（拉丁字母 script g），不是 ASCII 的 g。
    text = raw.replace("ɡ", "g").replace("ü", "ü").strip().lower()
    tone = 5
    letters = []
    for char in text:
        if char in TONE_MARKS:
            base, tone = TONE_MARKS[char]
            letters.append(base)
        elif char.isdigit():
            tone = int(char)
        else:
            letters.append(char)
    text = "".join(letters)
    if not text:
        return ""
    # 零聲母的拼寫（yi/ya/wu/wo…）先還原成「介音 + 韻母」再拆。
    if text.startswith("y"):
        rest = text[1:]
        if rest == "":
            text = "i"
        elif rest.startswith("u"):
            text = "ü" + rest[1:]
        elif rest.startswith("i"):
            text = rest
        else:
            text = "i" + rest
    elif text.startswith("w"):
        rest = text[1:]
        text = "u" + rest if rest else "u"
    initial = ""
    for candidate in INITIALS:
        if text.startswith(candidate):
            initial = candidate
            break
    final = text[len(initial):]
    if initial in ("j", "q", "x") and final.startswith("u"):
        final = "ü" + final[1:]
    # 舌尖元音：zhi/chi/shi/ri/zi/ci/si 的 i 不是 ㄧ，整個韻母不存在。
    if final == "i" and initial in ("zh", "ch", "sh", "r", "z", "c", "s"):
        final = ""
    # 拼音的縮寫寫法。
    final = {"ui": "uei", "iu": "iou", "un": "uen"}.get(final, final)
    if final not in FINALS:
        return ""
    body = INITIAL_MAP.get(initial, "") + FINALS[final]
    if tone == 5:
        return "˙" + body
    return body + TONE_MARK.get(tone, "")


def pinyin_to_zhuyin(text, syllables=None):
    """整個詞；有任何一個音節認不出來就整串放棄，避免只標一半。

    [syllables] 是白名單（真實資料裡出現過的音節）。給了就逐個核對：
    「AA」「ABC」這種非拼音會被擋掉，不會被硬拼成 ㄚㄚ。
    """
    if not text:
        return ""
    parts = [p for p in text.replace("·", " ").split() if p]
    if not parts:
        return ""
    out = []
    for part in parts:
        if "xx" in part.lower():
            return ""
        if syllables is not None and strip_tone(part) not in syllables:
            return ""
        syllable = zhuyin_syllable(part)
        if not syllable:
            return ""
        out.append(syllable)
    return " ".join(out)


# ── 汉语：新华字典（单字）+ 现代汉语词典（词语）─────────────────────
#
# 两份资料缺一不可：
#   * 新华字典 word.json：16,142 个**单字**的释义与读音，另一份没有单字；
#   * mapull/chinese-dictionary 的 word.json：320,349 条**词语**，现代汉语
#     （音乐／电脑／医院／交通 都在），而且自带拼音。
# 只用新华的话，查「音乐」「电脑」一律落空——它的词语表偏古汉语与书面语，
# 有「宸纶」却没有「医院」。只用 mapull 的话，单字全部查不到。


def cedict_pinyin(path):
    """简体/繁体 → 带声调数字的拼音。用来给新华的词语补读音。"""
    table = {}
    if not os.path.isfile(path):
        return table
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            if not line.strip() or line.startswith("#"):
                continue
            match = CEDICT_LINE.match(line.rstrip("\n"))
            if not match:
                continue
            trad, simp, pinyin, _gloss = match.groups()
            table.setdefault(simp, pinyin)
            table.setdefault(trad, pinyin)
    return table


def strip_tone(text):
    """去掉声调符号与数字，只留字母（用来验证音节是否合法）。"""
    out = []
    for char in text.replace("ɡ", "g"):
        if char in TONE_MARKS:
            out.append(TONE_MARKS[char][0])
        elif char.isdigit():
            continue
        else:
            out.append(char.lower())
    return "".join(out).replace("u:", "ü")


def valid_syllables(table):
    """CC-CEDICT 里出现过的音节集合。

    为什么需要它：`pinyin_to_zhuyin` 对 "AA"、"ABC" 这类非拼音会硬拼成
    ˙ㄚ˙ㄚ——那不是读音错，是根本没有读音。用真实资料里出现过的音节做白名单，
    宁可整条不标，也不要标出一个假的注音。
    """
    return {strip_tone(part) for pinyin in table.values()
            for part in pinyin.split() if strip_tone(part)}


def monophonic_chars(table):
    """只有一个读音的字。

    词语没有自己的拼音时，可以逐字拼——但只在每个字都只有一个读音时才安全。
    「音樂」的「樂」有 lè／yuè 两读，逐字拼会拼成 ㄌㄜˋ，那比不标更糟。
    """
    readings = collections.defaultdict(set)
    for word, pinyin in table.items():
        if len(word) != 1:
            continue
        first = pinyin.split()[0].lower() if pinyin.split() else ""
        if first:
            readings[word].add(first)
    return {char for char, values in readings.items() if len(values) == 1}


def xinhua_char_rows(char_pinyin, syllables):
    path = os.path.join(SRC, "xinhua-word.json")
    if not os.path.isfile(path):
        return
    with open(path, encoding="utf-8") as f:
        for item in json.load(f):
            head = (item.get("word") or "").strip()
            pinyin = (item.get("pinyin") or "").strip()
            text = (item.get("explanation") or "").strip()
            if len(head) != 1 or not text:
                continue
            char_pinyin.setdefault(head, pinyin)
            text = re.sub(r"\s*\n\s*", " ", text)
            reading = pinyin_to_zhuyin(pinyin, syllables)
            yield head, (f"[{reading}] " if reading else "") + text


def mapull_rows(syllables):
    path = os.path.join(SRC, "mapull-word.json")
    if not os.path.isfile(path):
        return
    with open(path, encoding="utf-8") as f:
        for item in json.load(f):
            head = (item.get("word") or "").strip()
            text = (item.get("explanation") or "").strip()
            if not head or not text:
                continue
            reading = pinyin_to_zhuyin((item.get("pinyin") or "").strip(), syllables)
            text = re.sub(r"\s*\n\s*", " ", text)
            yield head, (f"[{reading}] " if reading else "") + text


def xinhua_word_rows(table, mono, char_pinyin, syllables):
    path = os.path.join(SRC, "xinhua-ci.csv")
    if not os.path.isfile(path):
        return
    # 原档是 UTF-8，但夹着个别非法字节（约 17.4MB 处），
    # 用 replace 而不是严格解码：坏一个字符不该让整本字典丢掉。
    text = open(path, encoding="utf-8", errors="replace").read()
    for row in csv.reader(io.StringIO(text)):
        if len(row) < 2:
            continue
        head = row[0].strip()
        definition = row[1].strip()
        if not head or not definition or len(head) < 2:
            continue
        reading = pinyin_to_zhuyin(table.get(head, ""), syllables)
        if not reading and all(ch in mono for ch in head):
            parts = [pinyin_to_zhuyin(char_pinyin.get(ch, ""), syllables) for ch in head]
            if parts and all(parts):
                reading = " ".join(parts)
        definition = re.sub(r"\s*\n\s*", " ", definition)
        yield head, (f"[{reading}] " if reading else "") + definition


def zh_zh_rows():
    """单字 → 现代汉语词语 → 新华词语（补古语）。

    顺序即优先级：同一个词头只留第一次出现的那条。单字必须是新华的（只有它
    有），词语优先用现代汉语词典（解释是当代用法），新华独有的古语/书面语
    才在后面补上。
    """
    table = cedict_pinyin(os.path.join(SRC, "cedict.txt"))
    syllables = valid_syllables(table)
    mono = monophonic_chars(table)
    char_pinyin = {}
    seen = set()
    for generator in (
        xinhua_char_rows(char_pinyin, syllables),
        mapull_rows(syllables),
        xinhua_word_rows(table, mono, char_pinyin, syllables),
    ):
        for head, definition in generator:
            if head in seen:
                continue
            seen.add(head)
            yield head, definition


# ── 英汉／法汉的补充：CEDICT 家族反查 ────────────────────────────────

CEDICT_LINE = re.compile(r"^(\S+)\s+(\S+)\s+\[([^\]]*)]\s+/(.*)/\s*$")
# 只收「纯单词」的对应：整句、短语、专名一律跳过，否则会得到一堆
# 「to be in a hurry」这种永远查不到的词头。
WORD_ONLY = re.compile(r"^[A-Za-zÀ-ÖØ-öø-ÿ][A-Za-zÀ-ÖØ-öø-ÿ'\-]{1,24}$")


def reverse_rows(path, gloss_is_french):
    """把 CEDICT 格式的「汉 → 外」反成「外 → 汉」。

    同一个外语词可能对应十几个中文词条，按出现顺序收前 6 个；
    全收会让一个常用词（如 the）挂着上百个中文词，反而没法读。
    """
    table = collections.defaultdict(list)
    if not os.path.isfile(path):
        raise SystemExit(f"缺少 {path}")
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            if not line.strip() or line.startswith("#"):
                continue
            match = CEDICT_LINE.match(line.rstrip("\n"))
            if not match:
                continue
            trad, simp, pinyin, gloss = match.groups()
            head = simp if len(simp) <= len(trad) else trad
            for part in gloss.split("/"):
                part = part.strip()
                if not part or part.startswith("CL:"):
                    continue
                if not WORD_ONLY.match(part):
                    continue
                key = part.lower()
                if len(table[key]) >= 6:
                    continue
                entry = f"{head} [{pinyin}]" if pinyin else head
                if entry not in table[key]:
                    table[key].append(entry)
    for word in sorted(table):
        yield word, "；".join(table[word])


# ── 英漢：保留各個詞性，另列中文譯詞的解釋 ───────────────────────────

HAN = re.compile(r"[\u3400-\u9fff]")
EN_WORD = re.compile(r"[A-Za-zÀ-ÖØ-öø-ÿ0-9]+(?:[.'-][A-Za-zÀ-ÖØ-öø-ÿ0-9]+)*")
PARTS = {
    'n.': '名詞', 'a.': '形容詞', 'adj.': '形容詞', 'adv.': '副詞',
    'vt.': '及物動詞', 'vi.': '不及物動詞', 'v.': '動詞', 'pron.': '代名詞',
    'prep.': '介系詞', 'conj.': '連接詞', 'interj.': '感嘆詞', 'art.': '冠詞',
    'aux.': '助動詞', 'num.': '數詞', 'pl.': '複數', 'abbr.': '縮寫',
}


def chinese_glosses():
    # 只取完整、可獨立閱讀的詞解。單字通常一字多義，不能推斷對應哪個意思。
    result = {}
    with open(os.path.join(SRC, 'mapull-word.json'), encoding='utf-8') as source:
        for row in json.load(source):
            word = row['word'].strip()
            text = row.get('explanation', '').strip()
            # 冒號後多為帶「～」的例句，分號後常是同形異義的古義。
            text = re.split(r'[：；。]', text.lstrip('；'))[0].strip()
            if not 6 <= len(text) <= 90 or not 2 <= len(word) <= 8:
                continue
            if text.startswith(('见', '同“', '亦作', '一作', '参见', '旧', '古代', '犹', '谓')):
                continue
            if text.count('“') != text.count('”') or text.count('（') != text.count('）'):
                continue
            if not re.search(r'[➊-➓①-⑳～ㄧ｜|◇]|隐语|詈词|节气之一|九大行星', text):
                result[word] = text.replace(';', '，') + '。'
    return result


def english_definition(translation, glosses, traditional):
    lines, notes = [], {}
    for line in translation.replace(r'\r', '').split(r'\n'):
        line = ' '.join(line.split())
        if not HAN.search(line):
            continue
        part, _, text = line.partition(' ')
        if part in PARTS:
            line = PARTS[part] + '　' + traditional.convert(text.replace(', ', '、'))
            # 逐個譯詞完全匹配。標明解釋的對象，避免當作整個英文詞的定義。
            for term in re.split(r'[,，、;；]', text):
                term = term.strip()
                if term not in glosses and part in ('a.', 'adj.'):
                    term = term.removesuffix('的')
                if term in glosses and len(notes) < 3:
                    notes[term] = glosses[term]
                    break
        elif lines and part.startswith('[') and (traditional.convert(text) in lines[0] or 'DOS' in text):
            continue
        else:
            line = traditional.convert(line)
        if line not in lines:
            lines.append(line)
    return '\n'.join(lines + [traditional.convert(f'【{term}】{text}') for term, text in notes.items()])


def en_zh_rows():
    from opencc import OpenCC
    traditional = OpenCC('s2twp')
    glosses = chinese_glosses()
    with open(os.path.join(ROOT, 'tools', 'en-zh-usage.tsv'), encoding='utf-8') as source:
        usage = {word: text.replace(r'\n', '\n') for word, text in csv.reader(source, delimiter='\t')}
    entries, forms = {}, {}
    with open(os.path.join(SRC, 'ecdict.csv'), encoding='utf-8', newline='') as source:
        for row in csv.DictReader(source):
            word = row['word'].strip().rstrip('.')
            # 閱讀器只查選取的第一個單詞，排除整句與無法查到的長詞組。
            if len(word) > 48 or not EN_WORD.fullmatch(word):
                continue
            key = word.lower()
            if key in entries and row['word'].endswith('.'):
                continue
            definition = usage.pop(word, None) or english_definition(row['translation'], glosses, traditional)
            if not definition:
                continue
            phonetic = row['phonetic'].strip().replace('ә', 'ə')
            entries[key] = (word, phonetic, definition)
            # 0 是 ECDICT 明示的原形，避免自行去掉字尾而把無關的字當成原形。
            for field in row['exchange'].split('/'):
                if field.startswith('0:') and field[2:].lower() != key:
                    forms[key] = field[2:].lower()
    for word, definition in usage.items():
        entries[word.lower()] = (word, '', definition)
    for key, (word, phonetic, definition) in entries.items():
        base = entries.get(forms.get(key))
        if base and base[2] != definition:
            definition += f'\n原形　{base[0]}\n{base[2]}'
        if phonetic:
            definition = f'[{phonetic}]\n{definition}'
        yield word, definition


def build_en_zh():
    write_tsv('en-zh.tsv', en_zh_rows(), multiline=True)
    write_tsv('en-zh-extra.tsv', reverse_rows(os.path.join(SRC, 'cedict.txt'), False))


def main():
    if not os.path.isdir(SRC):
        raise SystemExit(f"缺少 {SRC}")
    if sys.argv[1:] not in ([], ["en-zh"]):
        raise SystemExit("用法：python tools/build_dict_sources.py [en-zh]")
    build_en_zh()
    if sys.argv[1:] == ["en-zh"]:
        return
    print("── 英英（WordNet）")
    write_tsv("en-en.tsv", wordnet_rows())
    print("── 汉语（新华字典）")
    write_tsv("zh-zh.tsv", zh_zh_rows())
    print("── 法汉补充（CFDICT 反查）")
    write_tsv("fr-zh-extra.tsv", reverse_rows(os.path.join(SRC, "cfdict.u8"), True))
    print("── 繁→简单字映射")
    write_trad_simp(os.path.join(SRC, "cedict.txt"))


def write_trad_simp(cedict_path):
    """繁体字 → 简体字。

    汉语词典用的是新华字典（简体）。App 的介面是繁體，使用者查「燈」「電腦」
    这类繁體詞时会全部落空——不是辞书不够全，是根本对不上字。
    这里生成一张**单字**映射表，查询落空时整串换成简体再试一次；
    比在每个词条后面再挂一份繁体副本省得多（280k 条会翻倍，映射表只有几十 KB）。

    同一个繁体字偶尔对应多个简体字（如「著」→「着／著」），取出现次数最多的那个。
    """
    if not os.path.isfile(cedict_path):
        raise SystemExit(f"缺少 {cedict_path}")
    counts = collections.Counter()
    with open(cedict_path, encoding="utf-8", errors="replace") as f:
        for line in f:
            if not line.strip() or line.startswith("#"):
                continue
            match = CEDICT_LINE.match(line.rstrip("\n"))
            if not match:
                continue
            trad, simp, _pinyin, _gloss = match.groups()
            if len(trad) != len(simp):
                continue
            for t, s in zip(trad, simp):
                if t != s:
                    counts[(t, s)] += 1
    best = {}
    for (t, s), n in counts.most_common():
        best.setdefault(t, s)
    path = os.path.join(SRC, "trad-simp.tsv")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        for t in sorted(best):
            f.write(t + "\t" + best[t] + "\n")
    print(f"trad-simp.tsv: {len(best)} pairs, {os.path.getsize(path) / 1024:.0f} KB")


if __name__ == "__main__":
    main()
