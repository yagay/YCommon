# Window safe area (Android 29+, target SDK 37)

Android 15 forces edge-to-edge when targeting API 35+. Do not hard-code status/navigation heights,
use deprecated opt-out flags, or set full-screen flags to hide accidental overlap.

## New native applications (default)

Both YCommon native templates and the YSuite plugin template use
`com.yagay.common.sdk.window.YSafeActivity` (from common-core, no UI/AndroidX dependency).
Use a NoActionBar theme, then normal `setContentView(...)` and `addContentView(...)`.
The base Activity handles safe content padding, system bar appearance, display cutouts, rotation,
gesture/three-button navigation and IME. Rebinding is idempotent and preserves initial padding.
System bar backgrounds remain painted by the window/theme; the system's three-button contrast scrim is retained.
No global lifecycle hook or package list is used.

```java
public final class MainActivity extends YSafeActivity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
    }
}
```

Only the screen's outer safe content owner should consume these insets. Do not also set
`fitsSystemWindows` or manually add status/navigation heights on children of the safe root.
On a dynamic theme change, recreate the Activity or call `refreshSafeSystemBars()`.

## Existing native apps and custom windows

An Activity using another base class can call `YWindowInsets.prepare(getWindow())` before content
layout, then `YWindowInsets.bind(root)` on the full-window root after inflation. For a root with
custom child handling, `bind(root, false)` passes the original insets; avoid applying them twice.
Use `unbind(root)` before replacing the listener. For custom icon contrast use
`YWindowInsets.appearance(window, darkSurface)` after decor attachment.
The API deliberately does not mutate an arbitrary Activity, ActionBar, dialog, floating window or Hook
target. Existing screens already handling insets should keep that owner. The legacy native
`CommonSystemBars` dashboard helper was removed in rc.17; Compose pages use `YCommonAppTheme`
for system-bar icon appearance and the host Activity / `YSafeScreen` for content insets.

## Compose

For a screen without an inset-owning Scaffold, use `YSafeScreen { ... }` from common-compose
after enabling edge-to-edge in the Activity. For a Material Scaffold already handling window insets,
use its content padding instead. Do not combine a safe-padding Activity root with a second Compose owner.
Immersive video or custom screens deriving YSafeActivity can return false from `useSafeSystemInsets()`.
AndroidX/Expo/React Native applications with their existing inset owners should use their native safe-area
solution, not adopt the native base class globally.

## Verification

YInsetPolicyTest checks status/gesture/button/cutout/IME/landscape combinations and repeated dispatch.
WindowInsetsInstrumentation exercises the platform binding and base Activity on API 29 and 35.
This is an emulator/inset contract, not a guarantee for arbitrary custom layouts or every OEM theme.
