package dev.yclient.app.ui.nowplaying

import org.junit.Assert.assertEquals
import org.junit.Test

class MiniSwipeTest {
    @Test
    fun longSwipeSwitchesTrack() {
        assertEquals(MiniSwipe.Result.NEXT, MiniSwipe.result(-400f, 1000f, 0f))
        assertEquals(MiniSwipe.Result.PREVIOUS, MiniSwipe.result(400f, 1000f, 0f))
    }

    @Test
    fun shortSlowSwipeReturnsBack() {
        assertEquals(MiniSwipe.Result.NONE, MiniSwipe.result(-100f, 1000f, -200f))
    }

    @Test
    fun flingWinsOverDistance() {
        assertEquals(MiniSwipe.Result.PREVIOUS, MiniSwipe.result(-50f, 1000f, 900f))
    }
}
