"""Check relative Markdown targets and section references in project documents."""
from pathlib import Path
import re
from urllib.parse import unquote, urlsplit

root = Path(__file__).resolve().parents[2]
docs = [p for pattern in ("*.md", "docs/**/*.md", ".github/**/*.md") for p in root.glob(pattern)]
count = 0
for doc in docs:
    for target in re.findall(r"\[[^]\n]*\]\(([^)\s]+)\)", doc.read_text(encoding="utf-8")):
        url = urlsplit(target)
        if url.scheme or url.netloc:
            continue
        p = (doc.parent / unquote(url.path)).resolve() if url.path else doc
        if not p.is_relative_to(root) or not p.exists():
            raise ValueError(f"{doc.name}: {target}")
        if url.fragment:
            heads = re.findall(r"^#+ (.+)$", p.read_text(encoding="utf-8"), flags=re.M)
            if url.fragment not in {re.sub(r"[^\w -]", "", h.lower()).replace(" ", "-") for h in heads}:
                raise ValueError(f"{doc.name}: missing section {target}")
        count += 1
print(f"Checked {count} local links in {len(docs)} documents")
