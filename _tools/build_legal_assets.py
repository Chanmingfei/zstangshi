# -*- coding: utf-8 -*-
"""
把 docs/legal/*.md 转成 App 内置 HTML（res/raw/legal_terms.html、legal_privacy.html）。

- 只做「够用的」Markdown 子集：标题、段落、粗体/斜体/行内代码、链接、无序/有序列表、
  引用块、表格、分隔线；不引第三方库。
- 颜色用 __BG__ / __TEXT__ 等占位符，由 LegalActivity 按当前浅色/深色主题替换。
用法：python _tools/build_legal_assets.py
"""
import html
import io
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "docs", "legal")
OUT = os.path.join(ROOT, "native", "app", "src", "main", "res", "raw")

TEMPLATE = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<style>
* { box-sizing: border-box; }
html, body { margin: 0; padding: 0; }
body { background: __BG__; color: __TEXT__; padding: 6px 0 32px;
  font-family: -apple-system, "Noto Sans SC", "PingFang SC", "HarmonyOS Sans SC", "Microsoft YaHei", sans-serif;
  font-size: 14.5px; line-height: 1.8; -webkit-text-size-adjust: 100%; word-wrap: break-word; }
main { padding: 0 18px; }
h1 { font-size: 21px; line-height: 1.35; margin: 8px 0 14px; color: __TEXT__; font-weight: 700; }
h2 { font-size: 16.5px; line-height: 1.45; margin: 26px 0 10px; color: __TEXT__; font-weight: 700; }
h3 { font-size: 15px; line-height: 1.45; margin: 18px 0 8px; color: __TEXT__; font-weight: 700; }
p { margin: 8px 0; }
strong { color: __TEXT__; font-weight: 700; }
em { color: __TEXT_SECONDARY__; font-style: normal; font-size: 13px; }
code { background: __SUNKEN__; color: __TEXT__; padding: 1px 5px; border-radius: 5px; font-size: 12.5px;
  font-family: ui-monospace, Menlo, Consolas, monospace; word-break: break-all; }
a { color: __BRAND__; word-break: break-all; }
hr { border: 0; border-top: 1px solid __BORDER__; margin: 20px 0; }
blockquote { margin: 12px 0; padding: 12px 14px; background: __SURFACE__; border-left: 3px solid __BRAND__;
  border-radius: 10px; color: __TEXT_SECONDARY__; }
blockquote p, blockquote li { color: __TEXT_SECONDARY__; }
blockquote strong { color: __TEXT__; }
blockquote h3 { margin-top: 8px; }
ul, ol { margin: 8px 0; padding-left: 20px; }
li { margin: 5px 0; }
.tw { overflow-x: auto; -webkit-overflow-scrolling: touch; margin: 12px 0; }
table { border-collapse: collapse; width: 100%; min-width: 560px; font-size: 12.8px; line-height: 1.62; }
th, td { border: 1px solid __BORDER__; padding: 7px 8px; vertical-align: top; text-align: left; word-break: break-word; }
th { background: __SUNKEN__; color: __TEXT__; font-weight: 700; white-space: nowrap; }
td { color: __TEXT_SECONDARY__; }
td strong { color: __TEXT__; }
</style>
</head>
<body>
<main>
__CONTENT__
</main>
</body>
</html>
"""

TABLE_SEP = re.compile(r"^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?\s*$")


def inline(s):
    s = html.escape(s, quote=False)
    s = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", s)
    s = re.sub(r"(?<!\*)\*(?!\*|\s)(.+?)(?<!\*)\*(?!\*)", r"<em>\1</em>", s)
    s = re.sub(r"`([^`]+)`", r"<code>\1</code>", s)
    s = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", r'<a href="\2">\1</a>', s)
    return s


def split_row(line):
    t = line.strip()
    if t.startswith("|"):
        t = t[1:]
    if t.endswith("|"):
        t = t[:-1]
    return [c.strip() for c in t.split("|")]


def convert(lines):
    out = []
    i = 0
    n = len(lines)
    while i < n:
        line = lines[i].rstrip("\n")
        s = line.strip()

        if not s:
            i += 1
            continue

        # 分隔线
        if re.match(r"^-{3,}\s*$", s):
            out.append("<hr>")
            i += 1
            continue

        # 标题
        m = re.match(r"^(#{1,4})\s+(.*)$", s)
        if m:
            lvl = len(m.group(1))
            if lvl == 1:
                out.append("<h1>%s</h1>" % inline(m.group(2)))
            elif lvl == 2:
                out.append("<h2>%s</h2>" % inline(m.group(2)))
            else:
                out.append("<h3>%s</h3>" % inline(m.group(2)))
            i += 1
            continue

        # 表格
        if s.startswith("|") and i + 1 < n and TABLE_SEP.match(lines[i + 1]):
            header = split_row(s)
            i += 2
            rows = []
            while i < n and lines[i].strip().startswith("|"):
                rows.append(split_row(lines[i]))
                i += 1
            h = "".join("<th>%s</th>" % inline(c) for c in header)
            body = []
            for r in rows:
                cells = r + [""] * (len(header) - len(r))
                body.append("<tr>" + "".join("<td>%s</td>" % inline(c) for c in cells) + "</tr>")
            out.append('<div class="tw"><table><thead><tr>%s</tr></thead><tbody>%s</tbody></table></div>'
                       % (h, "".join(body)))
            continue

        # 引用块（递归处理内部）
        if s.startswith(">"):
            inner = []
            while i < n and lines[i].strip().startswith(">"):
                t = lines[i].strip()
                t = t[1:]
                if t.startswith(" "):
                    t = t[1:]
                inner.append(t)
                i += 1
            out.append("<blockquote>%s</blockquote>" % convert(inner))
            continue

        # 无序列表
        if re.match(r"^[-*]\s+", s):
            items = []
            while i < n and re.match(r"^\s*[-*]\s+", lines[i]):
                items.append("<li>%s</li>" % inline(re.sub(r"^\s*[-*]\s+", "", lines[i].rstrip("\n")).strip()))
                i += 1
            out.append("<ul>%s</ul>" % "".join(items))
            continue

        # 有序列表
        if re.match(r"^\d+\.\s+", s):
            items = []
            while i < n and re.match(r"^\d+\.\s+", lines[i].rstrip("\n").strip()):
                items.append("<li>%s</li>" % inline(re.sub(r"^\d+\.\s+", "", lines[i].strip())))
                i += 1
            out.append("<ol>%s</ol>" % "".join(items))
            continue

        # 普通段落（连续普通行合成一段）
        para = [s]
        i += 1
        while i < n:
            nxt = lines[i].strip()
            if (not nxt or nxt.startswith("#") or nxt.startswith("|") or nxt.startswith(">")
                    or re.match(r"^[-*]\s+", nxt) or re.match(r"^\d+\.\s+", nxt)
                    or re.match(r"^-{3,}\s*$", nxt)):
                break
            para.append(nxt)
            i += 1
        out.append("<p>%s</p>" % inline(" ".join(para)))

    return "\n".join(out)


def build(src_name, dst_name):
    path = os.path.join(SRC, src_name)
    with io.open(path, encoding="utf-8") as f:
        lines = f.read().splitlines()
    content = convert(lines)
    doc = TEMPLATE.replace("__CONTENT__", content)
    os.makedirs(OUT, exist_ok=True)
    with io.open(os.path.join(OUT, dst_name), "w", encoding="utf-8", newline="\n") as f:
        f.write(doc)
    print("written", os.path.join(OUT, dst_name), len(doc), "chars")


if __name__ == "__main__":
    build("用户协议.md", "legal_terms.html")
    build("隐私政策.md", "legal_privacy.html")
