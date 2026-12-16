package com.example.daytracker.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropMathTest {
    private val bw = 1000f
    private val bh = 600f
    private fun near(a: Float, b: Float) = assertEquals(a, b, 0.01f)

    @Test fun initial_isWholeImage_orBiggestFrameOfThatShape() {
        assertEquals(fullCrop(bw, bh), initialCrop(bw, bh, null))
        val sq = initialCrop(bw, bh, 1f)
        near(600f, sq.width); near(600f, sq.height); near(200f, sq.left); near(0f, sq.top)
        val tall = initialCrop(bw, bh, 3f / 4f)
        near(450f, tall.width); near(600f, tall.height)
    }

    @Test fun move_staysInsideImage() {
        val r = CropRect(100f, 100f, 300f, 300f)
        val m = r.drag(CropHandle.MOVE, -500f, 900f, bw, bh, null, 50f)
        near(0f, m.left); near(400f, m.top); near(200f, m.width); near(200f, m.height)
    }

    @Test fun freeCorner_cannotShrinkBelowMinimumOrLeaveImage() {
        val r = CropRect(100f, 100f, 300f, 300f)
        val small = r.drag(CropHandle.TOP_LEFT, 500f, 500f, bw, bh, null, 50f)
        near(250f, small.left); near(250f, small.top); near(300f, small.right)
        val big = r.drag(CropHandle.BOTTOM_RIGHT, 5000f, 5000f, bw, bh, null, 50f)
        near(bw, big.right); near(bh, big.bottom)
    }

    @Test fun freeEdge_movesOnlyThatSide() {
        val r = CropRect(100f, 100f, 300f, 300f)
        val e = r.drag(CropHandle.RIGHT, 100f, 80f, bw, bh, null, 50f)
        near(400f, e.right); near(100f, e.left); near(100f, e.top); near(300f, e.bottom)
    }

    @Test fun fixedShape_keepsAspectAndAnchor() {
        val r = CropRect(100f, 100f, 300f, 200f) // 2:1
        val d = r.drag(CropHandle.BOTTOM_RIGHT, 100f, 0f, bw, bh, 2f, 20f)
        near(100f, d.left); near(100f, d.top)
        near(2f, d.width / d.height)
        near(300f, d.width)
    }

    @Test fun fixedShape_cannotGrowOutsideImage() {
        val r = CropRect(100f, 100f, 300f, 300f)
        val d = r.drag(CropHandle.BOTTOM_RIGHT, 5000f, 5000f, bw, bh, 1f, 20f)
        assertTrue(d.right <= bw + 0.01f && d.bottom <= bh + 0.01f)
        near(1f, d.width / d.height)
    }

    @Test fun fixedShape_topLeftKeepsBottomRight() {
        val r = CropRect(400f, 200f, 600f, 400f)
        val d = r.drag(CropHandle.TOP_LEFT, -100f, -100f, bw, bh, 1f, 20f)
        near(600f, d.right); near(400f, d.bottom); near(300f, d.width)
    }

    @Test fun fixedShape_edgesAreIgnored() {
        val r = CropRect(100f, 100f, 300f, 300f)
        assertEquals(r, r.drag(CropHandle.LEFT, 50f, 0f, bw, bh, 1f, 20f))
    }

    @Test fun changingShape_keepsFrameInsideAndCentred() {
        val r = CropRect(0f, 0f, 1000f, 600f)
        val s = r.withAspect(1f, bw, bh)
        near(600f, s.width); near(600f, s.height)
        assertEquals(r, r.withAspect(null, bw, bh))
    }
}
