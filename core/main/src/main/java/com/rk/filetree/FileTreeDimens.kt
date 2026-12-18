package com.rk.filetree

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Layout metrics of a single file tree row, shared by the row itself ([FileTreeNodeItem]) and the scroll container in
 * [FileTree] so the horizontal scroll range is derived from the row layout rather than from duplicated numbers.
 */
internal object FileTreeDimens {
    /** Indentation added per tree level. */
    val indentPerLevel = 16.dp

    /** Square slot holding the expand chevron, or an empty spacer for leaves. */
    val chevronSlot = 20.dp

    /** Gap between the chevron slot and the file icon. */
    val chevronSpacing = 4.dp

    /** Gap between the file icon and the file name. */
    val iconSpacing = 8.dp

    /**
     * Extra width the list needs beyond the viewport so that a row at [maxDepth] keeps as much room for its name as a
     * root level row: every level consumes one [indentPerLevel] of indentation.
     */
    fun extraWidthFor(maxDepth: Int): Dp = indentPerLevel * maxDepth
}
