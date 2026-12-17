package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor

enum class OniWidthClass {
    Compact,
    Medium,
    Expanded
}

@Immutable
data class OniWindowInfo(
    val maxWidth: Dp = 390.dp,
    val maxHeight: Dp = 844.dp,
    val widthClass: OniWidthClass = OniWidthClass.Compact,
    val isLandscape: Boolean = false,
    val useNavigationRail: Boolean = false,
    val useTwoPane: Boolean = false
)

val LocalOniWindowInfo = staticCompositionLocalOf { OniWindowInfo() }

fun computeOniWindowInfo(maxWidth: Dp, maxHeight: Dp): OniWindowInfo {
    val widthClass = when {
        maxWidth < 600.dp -> OniWidthClass.Compact
        maxWidth < 840.dp -> OniWidthClass.Medium
        else -> OniWidthClass.Expanded
    }
    val isLandscape = maxWidth > maxHeight
    val useNavigationRail = widthClass == OniWidthClass.Expanded || (isLandscape && maxWidth >= 600.dp)
    val useTwoPane = widthClass != OniWidthClass.Compact || (isLandscape && maxWidth >= 560.dp)
    return OniWindowInfo(
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        widthClass = widthClass,
        isLandscape = isLandscape,
        useNavigationRail = useNavigationRail,
        useTwoPane = useTwoPane
    )
}

@Composable
fun rememberOniWindowInfo(maxWidth: Dp, maxHeight: Dp): OniWindowInfo =
    remember(maxWidth, maxHeight) { computeOniWindowInfo(maxWidth, maxHeight) }

fun adaptiveColumnsForWidth(
    availableWidth: Dp,
    minItemWidth: Dp = 152.dp,
    minColumns: Int = 2,
    maxColumns: Int = 6,
    horizontalPadding: Dp = 0.dp
): Int {
    val usableWidth = availableWidth - horizontalPadding
    if (usableWidth <= 0.dp || minItemWidth <= 0.dp) return minColumns
    val raw = floor((usableWidth.value / minItemWidth.value).toDouble()).toInt()
    return raw.coerceIn(minColumns, maxColumns)
}

fun adaptiveBrowseColumns(availableWidth: Dp): Int = when {
    availableWidth < 300.dp -> 2
    availableWidth < 600.dp -> 3
    else -> 6
}

fun adaptiveMixColumns(availableWidth: Dp): Int = when {
    availableWidth < 300.dp -> 1
    availableWidth < 600.dp -> 2
    else -> 4
}

fun adaptiveContentMaxWidth(widthClass: OniWidthClass): Dp = when (widthClass) {
    OniWidthClass.Compact -> Dp.Unspecified
    OniWidthClass.Medium -> 760.dp
    OniWidthClass.Expanded -> 1040.dp
}
