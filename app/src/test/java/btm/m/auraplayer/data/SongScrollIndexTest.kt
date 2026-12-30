package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongScrollIndexTest {
    private fun song(id: Long, title: String) = Song(
        id = id,
        title = title,
        artist = "artist",
        album = "album",
        duration = 180_000L,
        uri = "aura://$id",
        cloud = true,
    )

    @Test
    fun titleAscSectionsFollowAZOrderAndPointAtFirstSongOfEachLetter() {
        val index = buildSongScrollIndex(listOf(song(1, "Apple"), song(2, "Banana"), song(3, "Blueberry")), SongSort.TITLE_ASC)
        assertEquals(listOf("A", "B"), index.sections.map { it.label })
        assertEquals(listOf(0, 1), index.sections.map { it.firstSongIndex })
    }

    @Test
    fun titleDescSectionsFollowZAOrderAndPointAtFirstSongOfEachLetter() {
        val index = buildSongScrollIndex(listOf(song(3, "Cherry"), song(2, "Banana"), song(1, "Apple")), SongSort.TITLE_DESC)
        assertEquals(listOf("C", "B", "A"), index.sections.map { it.label })
        assertEquals(listOf(0, 1, 2), index.sections.map { it.firstSongIndex })
    }

    @Test
    fun nonLatinScriptsCollapseIntoHashSoAlphabetIndexNeverOverflows() {
        assertEquals("#", extractSectionInitial("あいうえお"))
        assertEquals("#", extractSectionInitial("사랑"))
        assertEquals("#", extractSectionInitial("!!! ( instrumental )"))
        assertEquals("E", extractSectionInitial("Été"))
        val index = buildSongScrollIndex(
            listOf(
                song(1, "あの日"),
                song(2, "사랑"),
                song(3, "夜曲"),
                song(4, "Zoo"),
                song(5, "Apple"),
            ),
            SongSort.TITLE_ASC,
        )
        assertTrue(index.sections.isNotEmpty())
        assertTrue(index.sections.size <= 27)
        assertTrue(index.sections.all { it.label.length == 1 && (it.label[0] in 'A'..'Z' || it.label == "#") })
    }
}
