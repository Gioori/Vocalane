"""Writes the terms, privacy, third parties and Smart Lock pages in docs/ (English) and docs/<language>/ from the app's own texts."""
import pathlib
import xml.etree.ElementTree as ET

root = pathlib.Path(__file__).resolve().parent.parent
PAGES = (("TERMS", "terms_title", "terms"), ("PRIVACY", "privacy_page_title", "privacy"),
         ("THIRD_PARTIES", "third_title", "third"), ("SMART_LOCK", "lock_title", "lock_guide"))


def plain(text):
    return text.replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n")


for values, folder in (("values", "docs"), *((f"values-{x}", f"docs/{x}") for x in ("it", "es", "de", "fr", "pt"))):
    trees = [ET.parse(root / "app/src/main/res" / values / name).getroot() for name in ("legal.xml", "guide.xml")]
    strings = {e.get("name"): plain(e.text) for x in trees for e in x.iter("string")}
    arrays = {e.get("name"): [plain(i.text) for i in e] for x in trees for e in x.iter("string-array")}
    (root / folder).mkdir(exist_ok=True)
    for file, title, array in PAGES:
        parts = [f"# Vocalane: {strings[title][0].lower() + strings[title][1:]}"]
        if file != "SMART_LOCK":
            parts.append(strings["legal_updated"])
        for item in arrays[array]:
            heading, text = item.split("|", 1)
            parts += [f"## {heading}", text]
        (root / folder / f"{file}.md").write_text("\n\n".join(parts) + "\n", encoding="utf-8", newline="\n")
