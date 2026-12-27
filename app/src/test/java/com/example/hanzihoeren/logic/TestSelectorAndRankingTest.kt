package com.example.hanzihoeren.logic

import com.example.hanzihoeren.data.Ranking
import com.example.hanzihoeren.data.WordEntity
import com.example.hanzihoeren.data.WordStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TestSelectorAndRankingTest {

    private fun word(
        id: Long,
        seen: Int = 0,
        wrong: Int = 0,
        rank: Int = id.toInt(),
        pos: String = "NOUN"
    ) = WordEntity(
        id = id,
        hanzi = "字$id",
        pinyin = "zi$id",
        translation = "meaning$id",
        status = WordStatus.KNOWN,
        seenCount = seen,
        correctCount = (seen - wrong).coerceAtLeast(0),
        wrongCount = wrong,
        frequencyRank = rank,
        posTag = pos
    )

    @Test
    fun selectWeighted_emptyPool_returnsEmpty() {
        assertTrue(TestSelector.selectWeighted(emptyList(), 5).isEmpty())
    }

    @Test
    fun selectWeighted_clampsTo1ThroughPoolSize() {
        val pool = (1L..7L).map { word(it) }
        assertEquals(1, TestSelector.selectWeighted(pool, 0, Random(1)).size)
        assertEquals(1, TestSelector.selectWeighted(pool, -5, Random(1)).size)
        assertEquals(3, TestSelector.selectWeighted(pool, 3, Random(1)).size)
        assertEquals(7, TestSelector.selectWeighted(pool, 7, Random(1)).size)
        assertEquals(7, TestSelector.selectWeighted(pool, 50, Random(1)).size)
    }

    @Test
    fun selectWeighted_prioritizesWeakWordsAcrossFullPoolOver100() {
        val strongWords = (1L..150L).map { word(id = it, seen = 20, wrong = 0) }
        val weakWords = (151L..155L).map { word(id = it, seen = 10, wrong = 9) }
        val pool = strongWords + weakWords

        val selected = TestSelector.selectWeighted(pool, 5, Random(42))
        val selectedIds = selected.map { it.id }.toSet()
        assertEquals((151L..155L).toSet(), selectedIds)
    }

    @Test
    fun ranking_weakness_increasesWithWrongCount() {
        val strong = word(1, seen = 10, wrong = 0)
        val weak = word(2, seen = 10, wrong = 8)
        assertTrue(Ranking.weakness(weak) > Ranking.weakness(strong))
    }

    @Test
    fun ranking_n1Factor_favorsFlexiblePosAndHighFrequency() {
        val frequentNoun = word(1, rank = 100, pos = "NOUN")
        val rareNoun = word(2, rank = 5000, pos = "NOUN")
        val particle = word(3, rank = 100, pos = "PART")

        assertTrue(Ranking.n1Factor(frequentNoun) > Ranking.n1Factor(rareNoun))
        assertTrue(Ranking.n1Factor(frequentNoun) > Ranking.n1Factor(particle))
    }
}
