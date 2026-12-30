package com.yagay.common.ui

/** Shared structured evidence/diff models; rendering lives in common-compose. */
object CommonDetailDialogs {
    data class Detail(val group: String, val title: String, val description: String)
    data class Option(val id: String, val label: String, val locked: Boolean)
}
