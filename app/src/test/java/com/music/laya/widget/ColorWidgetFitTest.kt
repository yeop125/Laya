package com.music.laya.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** #58: the color card fills the widget it is shown in, upright or on its side. */
class ColorWidgetFitTest {
    private fun fitsInside(box: WidgetBox, wide: Boolean) {
        val fit = DesignFit.of(box, wide)
        val designW = if (wide) 338f else 158f
        // The card keeps its aspect, touches two opposite edges and never overflows.
        assertTrue(fit.padX >= -0.001f && fit.padY >= -0.001f)
        assertEquals(box.width, designW * fit.scale + 2 * fit.padX, 0.01f)
        assertEquals(box.height, 158f * fit.scale + 2 * fit.padY, 0.01f)
        assertTrue(fit.padX < 0.01f || fit.padY < 0.01f)
    }

    @Test fun aTabletOnItsSideFillsItsHeight() {
        // A 4x2 on a tablet held sideways: wide and short. The card fills the height and centres across.
        val landscape = WidgetBox(600f, 190f)
        val fit = DesignFit.of(landscape, wide = true)
        assertEquals(0f, fit.padY, 0.01f)
        assertEquals(190f / 158f, fit.scale, 0.001f)
        fitsInside(landscape, wide = true)
    }

    @Test fun everyOrientationAndShapeFits() {
        for (box in listOf(WidgetBox(440f, 300f), WidgetBox(600f, 190f), WidgetBox(250f, 110f), WidgetBox(338f, 158f))) {
            fitsInside(box, wide = true)
            fitsInside(box, wide = false)
        }
    }

    @Test fun noSizeLeavesTheDesignAsIs() {
        assertEquals(DesignFit(1f, 0f, 0f), DesignFit.of(null, wide = true))
    }
}
