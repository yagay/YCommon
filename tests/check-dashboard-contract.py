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

# Shared cards should align only their direct page summaries and leave normal labels alone.
components=(p/'CommonUiComponents.kt').read_text()
theme=(p/'UiTheme.kt').read_text()
assert 'fun pageSummary(value:String): TextView = CommonPageSummary(this, value)' in theme, 'Page notes do not participate in shared card spacing'
assert 'if (child is CommonPageSummary)' in components
assert 'child.setLeadingInset(indexOfChild(child) == 0)' in components
assert 'setPaddingRelative(nextInset, paddingTop, nextInset, paddingBottom)' in theme
assert 'setPaddingRelative(paddingStart, nextTop, paddingEnd, paddingBottom)' in theme
