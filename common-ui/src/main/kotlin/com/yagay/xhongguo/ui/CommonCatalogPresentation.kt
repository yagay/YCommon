package com.yagay.xhongguo.ui

/** Presentation only: a batch-eligible setting is not a checkbox in every context. */
object CommonCatalogPresentation {
    @JvmStatic fun checkbox(dashboard:Boolean, selectedForList:Boolean, favorite:Boolean, master:Boolean):Boolean =
        dashboard && selectedForList && !favorite && !master

    @JvmStatic fun detail(checkbox:Boolean,favorite:Boolean,summary:String,description:String,state:String,evidence:String):String {
        val label=when {
            checkbox -> ""
            favorite -> summary.ifBlank { description }
            else -> summary
        }
        return listOf(label,state,evidence).filter { it.isNotBlank() }.distinct().joinToString("\n")
    }

    /** Unknown icon names use the neutral tool symbol; known aliases remain stable across consumers. */
    @JvmStatic fun icon(name:String):String=when(name) {
        "settings","settings-2","sliders-horizontal","preferences" -> "tune"
        "layout-grid","apps" -> "grid"
        "list-filter","funnel" -> "filter"
        "book-open","reading" -> "book"
        "messages-square","comment","message" -> "message-circle"
        "play-circle" -> "play"
        "account","profile" -> "user"
        "briefcase","toolbox" -> "tools"
        "circle-play" -> "play"
        "share-2" -> "share"
        "app-window" -> "window"
        "archive-restore" -> "restore"
        "rotate-ccw" -> "reset"
        "file-output" -> "export"
        "cloud-download" -> "update"
        "refresh-cw" -> "refresh"
        "sun-moon" -> "theme"
        "key-round" -> "key"
        "user-round" -> "user"
        else -> name
    }
}
