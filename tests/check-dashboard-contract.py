#!/usr/bin/env python3
from pathlib import Path
p=Path(__file__).resolve().parents[1]/'common-ui/src/main/kotlin/com/yagay/xhongguo/ui'
cards=(p/'CommonDashboardCards.kt').read_text()
host=(p/'CommonCatalogHost.kt').read_text()
pages=(p/'CommonDashboardPages.kt').read_text()
assert 'values.chunked(if(t.metricsStacked)1 else 2)' in cards
assert 'state.target?.get()===group&&state.last==groups' in cards
assert 'state.expanded=if(open)null else g.title' in cards
assert 'if(observed)theme.success else theme.warning' in host
assert 'UiMotion.Route.TAB' in host
assert 'fun updateDashboardClient(' in host
assert 'fun standardTools(' in pages
assert 'Section("配置管理",config),\n            Section("诊断工具",diagnostic),Section("关于与支持",support),Section("进程管理",process)' in pages
print('Common dashboard layout and state contract checks passed')

assert 'fun home(' in pages and 'fun statusDevice(' in pages and 'fun statusClient(' in pages
assert 'CommonDashboardPages.home(cards,name,version,icon,status,' in host

# Page summaries added to a shared card align with its rows without changing
# page-level padding or the public JVM return type.
theme=(p/'UiTheme.kt').read_text()
ui=(p/'CommonUiComponents.kt').read_text()
assert 'fun pageSummary(value:String): TextView' in theme
assert 'override fun onViewAdded(child:View)' in ui and 'child.setInCommonCard(true)' in ui
assert 'override fun onViewRemoved(child:View)' in ui and 'child.setInCommonCard(false)' in ui
assert 'metrics.horizontalInset' in theme
summary=theme.split('internal class CommonPageSummary',1)[1]
assert 'setLineSpacing' not in summary
assert 'setPaddingRelative(nextInset, paddingTop, nextInset, paddingBottom)' in summary
assert 'indexOfChild(child) == 0' in ui
assert 'hasLeadingInset' in summary
assert 'setPaddingRelative(paddingStart, nextTop, paddingEnd, paddingBottom)' in summary
