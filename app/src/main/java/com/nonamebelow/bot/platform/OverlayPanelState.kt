package com.nonamebelow.bot.platform

/** Fixed dp geometry for the always-visible floating controls. */
internal object OverlayControlLayout {
    const val buttonSizeDp = 32
    const val buttonBodySizeDp = 17
    const val uploadDotSizeDp = 8
    const val dragHandleWidthDp = 10
    const val itemSpacingDp = 3

    const val widthDp = buttonSizeDp * 2 + itemSpacingDp * 2 + uploadDotSizeDp + 2 + dragHandleWidthDp + 4
    const val heightDp = buttonSizeDp + 4
}
