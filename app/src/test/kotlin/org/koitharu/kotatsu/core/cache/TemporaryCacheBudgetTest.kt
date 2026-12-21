package org.koitharu.kotatsu.core.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemporaryCacheBudgetTest {

    private val mib = CatalogueCacheBudget.MIB

    @Test
    fun allocationsNeverExceedEffectiveBudget() {
        val spaces = listOf(
            0L, 1L, 1024L,
            10L * mib,
            100L * mib,
            1536L * mib,
            100L * 1024L * mib,
        )

        for (capacity in CatalogueCacheBudget.supportedSizes) {
            for (free in spaces) {
                val budget = CatalogueCacheBudget.calculate(
                    capacity, free
                )

                val parts = listOf(
                    budget.catalogues,
                    budget.coverIndex,
                    budget.http,
                    budget.pages,
                    budget.favicons,
                    budget.text,
                    budget.images,
                )

                assertTrue(parts.all { it >= 0L })
                assertEquals(budget.total, parts.sum())
                assertTrue(budget.total <= free / 10L)
                assertTrue(budget.total <= capacity * mib)
            }
        }
    }

    @Test
    fun defaultBudgetAllocation() {
        val b = CatalogueCacheBudget.calculate(
            250, 10L * 1024L * mib
        )

        assertEquals(250L * mib, b.total)
        assertEquals(50L * mib, b.catalogues)
        assertEquals(10L * mib, b.coverIndex)
        assertEquals(90L * mib, b.images)
        assertEquals(375L * mib / 10L, b.http)
        assertEquals(375L * mib / 10L, b.pages)
        assertEquals(5L * mib, b.favicons)
        assertEquals(20L * mib, b.text)
    }

    @Test
    fun lowStorageReducesAllocations() {
        val normal = CatalogueCacheBudget.calculate(
            250, 10L * 1024L * mib
        )

        val low = CatalogueCacheBudget.calculate(
            250, 100L * mib
        )

        assertEquals(10L * mib, low.total)
        assertTrue(low.images < normal.images)
        assertTrue(low.http < normal.http)
        assertTrue(low.pages < normal.pages)
        assertTrue(low.text < normal.text)
        assertTrue(low.favicons < normal.favicons)
        assertTrue(low.catalogues < normal.catalogues)
        assertTrue(low.coverIndex < normal.coverIndex)
    }

    @Test
    fun zeroSpaceProducesZeroBudget() {
        val b = CatalogueCacheBudget.calculate(250, 0L)

        assertEquals(0L, b.total)
        assertEquals(0L, b.images)
        assertEquals(0L, b.http)
        assertEquals(0L, b.pages)
        assertEquals(0L, b.favicons)
        assertEquals(0L, b.text)
    }
}
