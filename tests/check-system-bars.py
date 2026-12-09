#!/usr/bin/env python3
"""Static common window ownership contract; not an Android screenshot test."""
from pathlib import Path
root=Path(__file__).resolve().parents[1]/'common-ui/src/main/kotlin/com/yagay/xhongguo/ui'
bars=(root/'CommonSystemBars.kt').read_text()
host=(root/'CommonCatalogHost.kt').read_text()
assert 'CommonSystemBars.bind(activity.window,shell,theme.page,theme.dark)' in host
assert 'CommonSystemBars.refresh(activity.window,shell,theme.page,theme.dark)' in host
assert 'root.setBackgroundColor(page)' in bars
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
