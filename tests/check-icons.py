from pathlib import Path
import re,xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]/'common-ui/src/main'
src=root/'kotlin/com/yagay/xhongguo/ui'
glyphs=dict(re.findall(r'^\s*"([\w-]+)" to "([^"]+)"', (src/'CommonIcons.kt').read_text(),re.M))
assert len(glyphs)>=50
assert len(set(glyphs.values()))==len(glyphs)
ns='{http://schemas.android.com/apk/res/android}'
for name,key in {'home':'home','features':'tune','status':'status','tools':'tools'}.items():
    xml=ET.parse(root/f'res/drawable/ic_nav_{name}.xml').getroot()
    p=xml.find('path')
    assert p.attrib[ns+'pathData']==glyphs[key] and p.attrib[ns+'strokeWidth']=='1.8'
assert 'CommonIcons.drawable(glyphs[i])' in (src/'SharedNavigation.kt').read_text()
assert 'CommonIcons.drawable(kind,tint)' in (src/'UiIcon.kt').read_text()
assert 'paths.getValue("help")' in (src/'CommonIcons.kt').read_text()
for name in ('module','power','refresh'):
    ET.parse(root/f'res/drawable/yc_notice_{name}.xml')
print('Shared icon registry, navigation geometry and monochrome notification resources passed')

assert 'override fun setTintList' in (src/'CommonIcons.kt').read_text()
assert 'override fun onStateChange' in (src/'CommonIcons.kt').read_text()

assert 'UiIcon(t.context,icon,tint,if(t.compact)20 else 24)' in (src/'CommonUiComponents.kt').read_text()
