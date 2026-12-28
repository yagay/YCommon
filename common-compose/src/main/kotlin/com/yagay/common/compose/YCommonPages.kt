package com.yagay.common.compose

import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import com.yagay.common.YAppearancePreferences
import com.yagay.xhongguo.ui.CommonIcons
import com.yagay.xhongguo.ui.UiTheme
import com.yagay.xhongguo.ui.UiPalette
import com.yagay.common.core.R

private val LocalNativeTheme = compositionLocalOf<UiTheme?> { null }

/** Shared palette, density and system bars are inherited by all hosted pages. */
@Composable
fun YCommonAppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { YAppearancePreferences.preferences(context) }
    var generation by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> generation++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    // Read config so follow-system mode tracks system night-mode changes.
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val theme = remember(context, configuration, generation) { YAppearancePreferences.theme(context) }
    val scheme = if (theme.dark) darkColorScheme() else lightColorScheme()
    val colors = scheme.copy(
        primary=Color(theme.accent), onPrimary=Color(theme.onAccent),
        primaryContainer=Color(theme.accentSoft), onPrimaryContainer=Color(theme.text),
        secondary=Color(theme.secondary), background=Color(theme.page), onBackground=Color(theme.text),
        surface=Color(theme.surface), onSurface=Color(theme.text), surfaceVariant=Color(theme.muted),
        onSurfaceVariant=Color(theme.secondary), outline=Color(theme.outline),
        error=Color(theme.danger), surfaceContainer=Color(theme.surface),
        surfaceContainerHigh=Color(theme.surface), surfaceContainerLow=Color(theme.surface),
        surfaceContainerHighest=Color(theme.muted), surfaceContainerLowest=Color(theme.surface)
    )
    val view = LocalView.current
    SideEffect {
        if (android.os.Build.VERSION.SDK_INT >= 30 && view.isAttachedToWindow) {
            val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            view.windowInsetsController?.setSystemBarsAppearance(if (theme.dark) 0 else mask, mask)
        }
    }
    CompositionLocalProvider(LocalNativeTheme provides theme) {
        MaterialTheme(colorScheme=colors, content=content)
    }
}

@Composable
fun YIcon(name: String, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    AndroidView(factory={ ImageView(it).apply {
        importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        scaleType=ImageView.ScaleType.FIT_CENTER
    } }, update={ it.setImageDrawable(CommonIcons.drawable(name, tint.toArgb())) }, modifier=modifier.size(24.dp))
}

data class YDestination(val id: String, val label: String, val icon: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YDashboardScaffold(
    title: String, destinations: List<YDestination>, selected: String,
    onSelect: (String) -> Unit, onBack: (() -> Unit)? = null,
    busy: Boolean = false, message: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit
) {
    Scaffold(
        containerColor=MaterialTheme.colorScheme.background,
        contentWindowInsets=WindowInsets.safeDrawing,
        topBar={
            TopAppBar(title={ Text(title, maxLines=1) },
                navigationIcon={ if(onBack!=null) { val backLabel=stringResource(R.string.yc_back); IconButton(onClick=onBack,modifier=Modifier.semantics { contentDescription=backLabel }) {
                    YIcon("chevron-right", Modifier.rotate(180f), MaterialTheme.colorScheme.onSurface)
                } } }, actions=actions,
                colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))
        },
        bottomBar={
            if(onBack==null && destinations.isNotEmpty()) NavigationBar(containerColor=MaterialTheme.colorScheme.surface) {
                destinations.forEach { item ->
                    NavigationBarItem(selected=selected==item.id, onClick={onSelect(item.id)},
                        icon={YIcon(item.icon)}, label={Text(item.label, maxLines=1)})
                }
            }
        }
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            if (busy) YProgress()
            if (message!=null) YNotice(message, error=true)
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
    }
}

@Composable
fun YPage(content: @Composable ColumnScope.() -> Unit) {
    val theme=LocalNativeTheme.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal=(theme?.pagePadding ?: 16).dp, vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy((theme?.cardGap ?: 8).dp), content=content)
}

@Composable
fun YSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val theme=LocalNativeTheme.current
    Column {
        if(title.isNotBlank()) Text(title, style=MaterialTheme.typography.titleSmall,
            color=MaterialTheme.colorScheme.onSurfaceVariant, modifier=Modifier.padding(start=4.dp,bottom=6.dp,top=4.dp))
        Card(Modifier.fillMaxWidth(), shape=RoundedCornerShape((theme?.cardRadius ?: 16).dp),
            colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),
            content=content)
    }
}

@Composable
fun YStatusLine(label: String, value: String, good: Boolean? = null, icon: String?=null) {
    val theme=LocalNativeTheme.current
    val tint=when(good) {
        true -> theme?.let { Color(it.success) } ?: MaterialTheme.colorScheme.primary
        false -> theme?.let { Color(it.warning) } ?: MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    ListItem(headlineContent={Text(label)}, leadingContent=if(icon!=null) ({YIcon(icon)}) else null,
        trailingContent={Text(value,color=tint,style=MaterialTheme.typography.labelMedium)},
        colors=ListItemDefaults.colors(containerColor=Color.Transparent))
}

@Composable
fun YActionRow(title:String, description:String?=null, icon:String?=null, enabled:Boolean=true, onClick:()->Unit) {
    // All common action rows retain a single accessible tap target.
    androidx.compose.foundation.layout.Box {
        ListItem(headlineContent={Text(title,color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha=.45f))},
            supportingContent=if(description!=null) ({Text(description)}) else null,
            leadingContent=if(icon!=null) ({YIcon(icon)}) else null,
            trailingContent={YIcon("chevron-right",Modifier.size(20.dp))},
            modifier=Modifier.clickable(enabled=enabled,onClick=onClick),
            colors=ListItemDefaults.colors(containerColor=Color.Transparent))
    }
}
@Composable
fun YNotice(message:String, error:Boolean=false) {
    Surface(Modifier.fillMaxWidth(),color=if(error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant) {
        Text(message, modifier=Modifier.padding(12.dp), style=MaterialTheme.typography.bodyMedium,
            color=if(error)MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun YEmptyState(message:String) {
    Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        YIcon("info")
        Text(message,Modifier.padding(top=8.dp),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun YSearchField(value:String, onChange:(String)->Unit, hint:String) {
    OutlinedTextField(value,onChange,Modifier.fillMaxWidth(),singleLine=true,
        placeholder={Text(hint)},leadingIcon={YIcon("search")},
        trailingIcon=if(value.isNotEmpty()) ({IconButton(onClick={onChange("")}){YIcon("close")}}) else null)
}

@Composable
fun YPluginEntry(name:String, description:String, enabled:Boolean, interactive:Boolean,
                 onEnable:(Boolean)->Unit,onOpen:()->Unit, actions:@Composable ColumnScope.()->Unit={}) {
    YSection("") {
        ListItem(headlineContent={Text(name,style=MaterialTheme.typography.titleMedium)},
            supportingContent={Text(description)}, leadingContent={YIcon("layers")},
            trailingContent={Switch(enabled, onEnable, enabled=interactive)},
            colors=ListItemDefaults.colors(containerColor=Color.Transparent))
        YActionRow(stringResource(R.string.yc_open),icon="chevron-right",enabled=interactive&&enabled,onClick=onOpen)
        actions()
    }
}

@Composable
fun YEmbeddedPage(id:String, factory:(android.content.Context)->View) {
    key(id) { AndroidView(factory=factory,modifier=Modifier.fillMaxSize()) }
}

/** Common appearance settings; same preferences and palette consumed by native View pages. */
@Composable
fun YAppearanceSettings(title:String, themeLabel:String, densityLabel:String, paletteLabel:String, resetLabel:String,
                        modeLabels:List<String>, paletteLabels:List<String>) {
    val context=LocalContext.current
    val theme=LocalNativeTheme.current ?: YAppearancePreferences.theme(context)
    var dialog by rememberSaveable { mutableStateOf("") }
    var custom by rememberSaveable { mutableStateOf("%06X".format(theme.customRgb and 0xffffff)) }
    YSection(title) {
        YActionRow(themeLabel,modeLabels.getOrElse(theme.mode){modeLabels.firstOrNull().orEmpty()},"theme"){dialog="theme"}
        YSettingSwitch(densityLabel,theme.compact,{YAppearancePreferences.setCompact(context,it)})
        YActionRow(paletteLabel,paletteLabels.getOrElse(theme.paletteId){UiPalette.choice(theme.paletteId).name},"palette"){dialog="palette"}
        YActionRow(resetLabel,icon="reset"){dialog="reset"}
    }
    if(dialog=="reset") YConfirmationDialog(resetLabel,resetLabel,{dialog="";YAppearancePreferences.reset(context)},{dialog=""})
    if(dialog=="theme" || dialog=="palette") {
        val isTheme=dialog=="theme"
        val labels=if(isTheme)modeLabels else paletteLabels
        AlertDialog(onDismissRequest={dialog=""},title={Text(if(isTheme)themeLabel else paletteLabel)},
            text={Column(Modifier.verticalScroll(rememberScrollState())){
                labels.forEachIndexed { i, label ->
                    val selected=if(isTheme)theme.mode==i else theme.paletteId==i
                    ListItem(headlineContent={Text(label)},trailingContent={RadioButton(selected, onClick={
                        if(isTheme){YAppearancePreferences.setMode(context,i);dialog=""} else if(i==UiPalette.CUSTOM)dialog="color" else {YAppearancePreferences.setPalette(context,i);dialog=""}
                    })}, modifier=Modifier.clickable { if(isTheme){YAppearancePreferences.setMode(context,i);dialog=""} else if(i==UiPalette.CUSTOM)dialog="color" else {YAppearancePreferences.setPalette(context,i);dialog=""} })
                }
            }},confirmButton={TextButton(onClick={dialog=""}){Text(stringResource(R.string.yc_cancel))}})
    }
    if(dialog=="color") AlertDialog(onDismissRequest={dialog=""}, title={Text(paletteLabel)},
        text={OutlinedTextField(custom,{custom=it},singleLine=true,label={Text("RGB (RRGGBB)")},
            isError=UiPalette.parse(custom)==null)},
        confirmButton={TextButton(enabled=UiPalette.parse(custom)!=null,onClick={
            UiPalette.parse(custom)?.let { YAppearancePreferences.setCustomColor(context,it) };dialog=""
        }){Text(stringResource(R.string.yc_save))}},
        dismissButton={TextButton(onClick={dialog=""}){Text(stringResource(R.string.yc_cancel))}})
}

@Composable
fun YHostLanguagePicker(title:String, choice:String, onSelect:(String)->Unit) {
    YSection(title) {
        val choices = listOf(com.yagay.common.sdk.locale.YLocalePolicy.SYSTEM) + com.yagay.common.sdk.locale.YLocalePolicy.LANGUAGES
        choices.distinct().forEach { tag ->
            val label=if(tag==com.yagay.common.sdk.locale.YLocalePolicy.SYSTEM)stringResource(R.string.yc_system)
                else com.yagay.common.sdk.locale.YLocalePolicy.displayName(tag,java.util.Locale.forLanguageTag(tag))
            ListItem(headlineContent={Text(label)}, trailingContent={RadioButton(choice==tag,onClick={onSelect(tag)})},
                modifier=Modifier.clickable { onSelect(tag) }, colors=ListItemDefaults.colors(containerColor=Color.Transparent))
        }
    }
}
