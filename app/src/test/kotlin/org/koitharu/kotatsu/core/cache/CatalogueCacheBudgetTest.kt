package org.koitharu.kotatsu.core.cache

import org.junit.Assert.*
import org.junit.Test

class CatalogueCacheBudgetTest {

    private val mib = CatalogueCacheBudget.MIB

    @Test
    fun defaultBudget() {
        val budget = CatalogueCacheBudget.calculate(
            250, 10000L * mib
        )

        assertEquals(250L * mib, budget.total)
        assertEquals(50L * mib, budget.catalogues)
        assertEquals(10L * mib, budget.coverIndex)
    }

    @Test
    fun invalidPreferenceUsesDefault() {
        assertEquals(
            250,
            CatalogueCacheBudget.normalize(-1),
        )
    }

    @Test
    fun supportedPreferencesArePreserved() {
        for (size in CatalogueCacheBudget.supportedSizes) {
            assertEquals(
                size,
                CatalogueCacheBudget.normalize(size),
            )
        }
    }

    @Test
    fun lowStorageReducesBudget() {
        val budget = CatalogueCacheBudget.calculate(
            250, 1000L * mib
        )

        assertEquals(100L * mib, budget.total)
    }

    @Test
    fun fullVolumeHasNoAllocation() {
        val budget = CatalogueCacheBudget.calculate(
            250, 0L
        )

        assertEquals(0L, budget.total)
        assertEquals(0L, budget.catalogues)
        assertEquals(0L, budget.coverIndex)
    }

    @Test
    fun allocationsNeverExceedEffectiveBudget() {
        for (size in CatalogueCacheBudget.supportedSizes) {
            val budget = CatalogueCacheBudget.calculate(
                size, 100000L * mib
            )

            assertTrue(budget.remaining >= 0)
            assertEquals(size * mib, budget.total)
        }
    }
}
