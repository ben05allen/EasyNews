package dev.easynews

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class HistoryTest {
    private val today = LocalDate.of(2027, 1, 2)

    private fun story(id: Int, age: Long) = Story(
        "https://news.web.nhk/news/easy/ne$id/ne$id.html", today.minusDays(age), "Story $id", ""
    )

    @Test fun keepsEntireFeedAndAccumulatesOlderStoriesAcrossRestarts() {
        val first = (1..50).map { story(it, it.toLong()) }
        val stored = encode(mergeHistory(first, emptyList(), today))
        val next = listOf(story(0, 0)) + first.take(49)
        val merged = mergeHistory(next, decode(stored), today)
        assertEquals(listOf(next.first()) + first, merged)
        assertEquals(merged, mergeHistory(next, merged, today))
    }

    @Test fun countsTodayAndThePrevious89TokyoDatesAcrossNewYear() {
        val cutoff = story(1, 89)
        val fresh = story(2, 0)
        val old = story(3, 90)
        val cached = listOf(old, cutoff)
        assertEquals(listOf(fresh, cutoff), mergeHistory(listOf(fresh, old), cached, today))
        assertEquals(listOf(fresh), mergeHistory(emptyList(), cached + fresh, today.plusDays(1)))
    }

    @Test fun prefersCorrectionsWithoutReorderingStoriesOnTheSameDay() {
        val original = story(1, 1)
        val corrected = original.copy(title = "Corrected")
        val newer = story(2, 1)
        val earlier = story(3, 1)
        val merged = mergeHistory(listOf(newer, corrected), listOf(original, earlier), today)
        assertEquals(listOf(newer, corrected, earlier), merged)
    }
}
