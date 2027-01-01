from html import escape as esc
from pathlib import Path
import json

root = Path(__file__).parent
out = root / "dist"
copy = json.loads((root / "copy.json").read_text())
policy = json.loads((root / "privacy.json").read_text())
icons = [
    '<path d="M4 11v7a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-7M12 3v12m-4-4 4 4 4-4"/>',
    '<circle cx="10.7" cy="10.7" r="5.5"/><path d="m15 15 5 5"/>',
    '<path d="M3 8a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
    '<rect x="5" y="9" width="14" height="11" rx="3"/><path d="M8 9V7a4 4 0 1 1 8 0v2m-4 4v3"/>',
]
image_names = ["inbox", "detail", "collections"]
disclosure = {
    "en": "Actual Android screens · Traditional Chinese",
    "zh-TW": "Android 應用程式實際畫面",
    "ja": "Android アプリの実際の画面（繁体字中国語）",
    "ko": "실제 Android 앱 화면(번체 중국어)",
}
labels = {"en": "English", "zh-TW": "繁體中文", "ja": "日本語", "ko": "한국어"}
support = "https://github.com/Chancecmh1019/Enfold/issues"

def icon(idx):
    return f'<svg viewBox="0 0 24 24" aria-hidden="true">{icons[idx]}</svg>'

def make(lang, is_privacy, explicit):
    t, p = copy[lang], policy[lang]
    home, privacy = f"/{lang}/", f"/{lang}/privacy/"
    options = f'<option value="auto">{esc(t["auto"])}</option>' + "".join(
        f'<option value="{l}" lang="{l}"{" selected" if l == lang and explicit else ""}>{esc(name)}</option>'
        for l, name in labels.items()
    )
    doc_title = p["title"] if is_privacy else "Enfold"
    desc = p["lead"] if is_privacy else t["lead"]
    header = f'''<a class="skip" href="#main">{esc(t["skip"])}</a>
<header class="shell header"><a class="brand" href="{home}"><img src="/assets/icon.svg" alt="" width="39" height="39">Enfold</a>
<nav class="headlinks" aria-label="Enfold"><a href="{home}#tour">{esc(t["tours"])}</a><label class="language"><select aria-label="{esc(t["lang"])}">{options}</select></label></nav></header>'''
    footer = f'''<footer class="footer"><div class="shell"><p>{esc(t["footer"])}</p>
<nav aria-label="Chance Studio"><a href="{privacy}">{esc(t["privacy"])}</a><a href="{support}">{esc(t["support"])}</a></nav></div></footer>'''
    if is_privacy:
        contents = ''.join(f'<a href="#{esc(s["id"])}">{esc(s["title"])}</a>' for s in p["sections"])
        sections = ""
        for s in p["sections"]:
            paragraphs = "".join(f"<p>{esc(v)}</p>" for v in s["paragraphs"])
            links = "".join(f'<li><a href="{esc(url)}">{esc(label)}</a></li>' for label, url in s.get("links", []))
            sections += f'<section id="{esc(s["id"])}"><h2>{esc(s["title"])}</h2>{paragraphs}'+(f'<ul>{links}</ul>' if links else "")+"</section>"
        main = f'''<main id="main" class="shell policy"><p class="eyebrow">Enfold</p><h1>{esc(doc_title)}</h1><p class="lead">{esc(desc)}</p><p class="date">{esc(p["revised"])}</p><nav aria-label="{esc(doc_title)}">{contents}</nav><article>{sections}</article></main>'''
    else:
        tag, headline, lead = esc(t["tag"]), "".join(f"<span>{esc(v)}</span>" for v in t["title"]), esc(t["lead"])
        buttons = "".join(f'<button type="button" aria-pressed="{str(i==0).lower()}" aria-controls="phone-preview">{esc(v)}</button>' for i,v in enumerate(t["tabs"]))
        panels = "".join(f'<img data-panel="{i}" src="/assets/{image_names[i]}.webp" alt="{esc(t["screens"][i])}: {esc(t["screenlead"][i])}"'+(' hidden loading="lazy"' if i else ' fetchpriority="high"')+'>' for i in range(3))
        cards = "".join(f'<section class="card">{icon(i)}<div><h3>{esc(title)}</h3><p>{esc(d)}</p></div></section>' for i,(title,d) in enumerate(t["features"]))
        main = f'''<main id="main"><div class="shell hero"><div class="hero-copy"><p class="eyebrow">{tag}</p><h1>{headline}</h1><p>{lead}</p><a class="pill" href="#tour">{esc(t["cta"])}</a></div>
<figure class="stage" data-screen="0" aria-label="{esc(t["preview"])}"><figcaption>{esc(disclosure[lang])}</figcaption><div class="device" id="phone-preview" aria-live="polite">{panels}</div><div class="glass" role="group" aria-label="{esc(t["preview"])}">{buttons}</div></figure></div>
<section class="shell section" id="tour"><p class="eyebrow">{esc(t["tourtag"])}</p><h2>{esc(t["tourtitle"])}</h2><div class="cards">{cards}</div></section>
<section class="closing section"><div class="shell"><h2>{esc(t["closing"])}</h2><p>{esc(t["closingcopy"])}</p></div></section></main>'''
    alts = "".join(f'<link rel="alternate" hreflang="{l}" href="/{l}/{"privacy/" if is_privacy else ""}">' for l in labels)
    return f'''<!doctype html>
<html lang="{lang}"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><meta name="description" content="{esc(desc)}"><meta name="theme-color" content="#f2f4e9"><title>{esc(doc_title)}{' | Enfold' if is_privacy else ''}</title>{alts}<link rel="icon" href="/assets/icon.svg" type="image/svg+xml"><link rel="stylesheet" href="/assets/site.css"><script src="/assets/site.js" defer></script></head>
<body data-page="{'privacy' if is_privacy else 'home'}" data-explicit="{str(explicit).lower()}">{header}{main}{footer}</body></html>'''

for lang in copy:
    for is_privacy in (False, True):
        rel = Path(lang) / ("privacy" if is_privacy else "")
        p = out / rel
        p.mkdir(parents=True, exist_ok=True)
        (p / "index.html").write_text(make(lang, is_privacy, True))
for is_privacy in (False, True):
    p = out / ("privacy" if is_privacy else "")
    p.mkdir(exist_ok=True)
    (p / "index.html").write_text(make("en", is_privacy, False))
