package com.example.ui.widgets.defaultpack.compactqueue

import com.example.ui.widgets.core.OniWidgetPlugin
import com.example.ui.widgets.core.OniWidgetRenderer
import com.example.ui.widgets.core.WidgetSize

class CompactQueueWidgetPlugin : OniWidgetPlugin {
    override val id: String = "oni.compactqueue"
    override val packId: String = "default.pack"
    override val name: String = "Compact Queue"
    override val description: String = "Current track plus tappable Up Next songs."
    override val supportedSizes: Set<WidgetSize> = setOf(
        WidgetSize.SIZE_4X2,
        WidgetSize.SIZE_4X4
    )

    override fun createRenderer(): OniWidgetRenderer = CompactQueueWidgetRenderer()
}
