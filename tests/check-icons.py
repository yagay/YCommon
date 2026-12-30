from pathlib import Path
import re
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
src = root / "common-ui/src/main/kotlin/com/yagay/common/ui"
glyphs = dict(re.findall(r'^\s*"([\w-]+)" to "([^"]+)"', (src / "CommonIcons.kt").read_text(encoding="utf-8"), re.M))
assert len(glyphs) >= 50
assert len(set(glyphs.values())) == len(glyphs)
allowed = re.compile(r"^[MLHVCSQTAZmlhvcsqtaz0-9,.\-\s]+$")
for name, path in glyphs.items():
    assert allowed.match(path), f"unsupported SVG path syntax in icon {name}: {path}"
    assert path.lstrip().upper().startswith("M"), f"icon {name} must start with M"

ns = "{http://schemas.android.com/apk/res/android}"
for name, key in {"home": "home", "features": "tune", "status": "status", "tools": "tools"}.items():
    xml = ET.parse(root / f"common-ui/src/main/res/drawable/ic_nav_{name}.xml").getroot()
    p = xml.find("path")
    assert p.attrib[ns + "pathData"] == glyphs[key] and p.attrib[ns + "strokeWidth"] == "1.8"
for name in ("module", "power", "refresh"):
    ET.parse(root / f"common-ui/src/main/res/drawable/yc_notice_{name}.xml")

icons = (src / "CommonIcons.kt").read_text(encoding="utf-8")
for symbol in ("fun ids(", "fun supports(", "fun pathData(", "fun resolvedPath(", "fun notificationIcon("):
    assert symbol in icons, f"CommonIcons missing {symbol}"
assert "PathParser" not in icons and "Drawable" not in icons
assert "data.getValue(\"help\")" in icons

pages = (root / "common-compose/src/main/kotlin/com/yagay/common/compose/YCommonPages.kt").read_text(encoding="utf-8")
for symbol in ("PathParser", "CommonIcons.resolvedPath", "Canvas", "Stroke(width = 1.8f", "StrokeCap.Round", "StrokeJoin.Round"):
    assert symbol in pages, f"Compose YIcon missing {symbol}"
for removed in ("UiIcon.kt", "SharedNavigation.kt", "CommonUiComponents.kt"):
    assert not (src / removed).exists(), f"native icon consumer still present: {removed}"
print("Shared icon registry, Compose path renderer and monochrome notification resources passed")
