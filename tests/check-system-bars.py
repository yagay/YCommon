#!/usr/bin/env python3
"""Static common window ownership contract; not an Android screenshot test."""
from pathlib import Path
root=Path(__file__).resolve().parents[1]/'common-ui/src/main/kotlin/com/yagay/xhongguo/ui'
bars=(root/'CommonSystemBars.kt').read_text()
host=(root/'CommonCatalogHost.kt').read_text()
assert 'CommonSystemBars.bind(activity.window,shell,theme.page,theme.dark,nav,SharedNavigation.backgroundColor(theme))' in host
assert 'CommonSystemBars.refresh(activity.window,shell,theme.page,theme.dark)' in host
assert 'root.background=background' in bars
assert 'paint.color=page' in bars
assert 'paint.color=navigationColor' in bars
assert 'if(navigation?.visibility!=View.VISIBLE)return' in bars
assert 'background.insets(nav.bottom,nav.left,nav.right,bars.top)' in bars
assert 'WindowInsetsCompat.Type.navigationBars()' in bars
assert host.count('CommonSystemBars.refreshNavigationBackdrop(shell)')==2
nav=(root/'SharedNavigation.kt').read_text()
assert 'backgroundColor(theme:UiTheme):Int=theme.surface' in nav
assert 'ColorStateList.valueOf(backgroundColor(theme))' in nav
assert 'window.setBackgroundDrawable(ColorDrawable(page))' in bars
assert 'window.isNavigationBarContrastEnforced=false' in bars
assert 'window.navigationBarColor=Color.TRANSPARENT' in bars
assert 'controller.isAppearanceLightStatusBars=!dark' in bars
assert 'controller.isAppearanceLightNavigationBars=!dark' in bars
assert bars.index('if(!decor.isAttachedToWindow')<bars.index('WindowCompat.getInsetsController(')
assert 'addOnWindowFocusChangeListener(focus)' in bars and 'removeOnWindowFocusChangeListener(focus)' in bars
assert 'maxOf(bars.bottom,ime.bottom)' in bars
assert 'WindowInsetsCompat.Type.displayCutout()' in bars
print('Common system bar ownership checks passed')

repo=Path(__file__).resolve().parents[1]
core=repo/'common-core/src/android/java/com/yagay/common/sdk/window'
assert 'YWindowInsets.bind(content)' in (core/'YSafeActivity.java').read_text()
assert 'WindowInsets.Type.displayCutout()' in (core/'YWindowInsets.java').read_text()
assert 'WindowInsets.Type.ime()' in (core/'YWindowInsets.java').read_text()
assert 'binding.original' in (core/'YWindowInsets.java').read_text()
for template in ('managed-app','android-app'):
    p=repo/'templates'/template/'app/src/main/java/com/yagay/template/MainActivity.java'
    assert 'extends YSafeActivity' in p.read_text(),template
print('Default safe Activity template contract passed')
# Core is also copied into consumer source sets; an AAR-only generated R is absent there.
assert 'import com.yagay.common.core.R;' not in (core/'YWindowInsets.java').read_text()
