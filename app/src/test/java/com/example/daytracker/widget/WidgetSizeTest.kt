package com.example.daytracker.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSizeTest {
    @Test fun oneByOne_isSmall() = assertEquals(WidgetSize.SMALL, WidgetSize.forSize(70, 70))

    @Test fun twoByOne_isSmall() = assertEquals(WidgetSize.SMALL, WidgetSize.forSize(146, 70))

    @Test fun shortButWide_isSmall() = assertEquals(WidgetSize.SMALL, WidgetSize.forSize(300, 70))

    @Test fun defaultThreeByTwo_isMedium() = assertEquals(WidgetSize.MEDIUM, WidgetSize.forSize(200, 140))

    @Test fun fourByTwo_isLarge() = assertEquals(WidgetSize.LARGE, WidgetSize.forSize(280, 140))

    @Test fun tallAndNarrow_isLarge() = assertEquals(WidgetSize.LARGE, WidgetSize.forSize(200, 220))

    @Test fun threeByThree_isMedium() = assertEquals(WidgetSize.MEDIUM, WidgetSize.forSize(200, 180))
}
