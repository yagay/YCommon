package com.yagay.common

import android.content.Context
import com.yagay.common.hosted.YHostedUi

/**
 * Legacy entry point kept as a thin alias for [YHostedUi].
 * New hosted plugins should use [YHostedUi] and the component classes in
 * [com.yagay.common.hosted] directly.
 */
class YHostedViews(context: Context) : YHostedUi(context)
