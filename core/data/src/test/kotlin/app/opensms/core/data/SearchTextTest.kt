package app.opensms.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchTextTest {
    @Test
    fun `it does not distinguish accents or capital letters`() {
        assertEquals(3..9, SearchText("cancion").positionIn("La Canción"))
        assertEquals(3..9, SearchText("CANCIÓN").positionIn("La cancion"))
        assertEquals(0..5, SearchText("mañana").positionIn("Manana"))
    }

    @Test
    fun `spaces around the text do not matter`() {
        assertEquals(0..2, SearchText(" ana ").positionIn("Ana"))
    }

    @Test
    fun `it finds nothing without a match or without a text`() {
        assertNull(SearchText("luis").positionIn("Ana"))
        assertNull(SearchText("  ").positionIn("Ana"))
    }

    @Test
    fun `an emoji does not move the position`() {
        assertEquals(3..5, SearchText("ana").positionIn("\uD83D\uDE00 Ana"))
    }

    @Test
    fun `the characters with a meaning in a pattern are escaped`() {
        assertEquals("%50\\%%", SearchText("50%").pattern)
        assertEquals("%b\\_x%", SearchText("b_x").pattern)
    }
}
