package com.shop.salesapp.ui.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ReturnPieceStepperTest {
    @Test fun increasesOnlyUpToQuantityLeftAfterPreviousReturns() {
        val remaining = 3.0 - 1.0
        val one = stepReturnPieces(0, 1, remaining)
        val two = stepReturnPieces(one, 1, remaining)
        assertEquals(1, one)
        assertEquals(2, two)
        assertEquals(two, stepReturnPieces(two, 1, remaining))
    }

    @Test fun decreasesToZeroAndStops() {
        val zero = stepReturnPieces(1, -1, 2.0)
        assertEquals(0, zero)
        assertEquals(zero, stepReturnPieces(zero, -1, 2.0))
    }

    @Test fun clampsSelectionIfRemainingStockChanges() {
        assertEquals(1, stepReturnPieces(2, 0, 1.0))
        assertEquals(0, stepReturnPieces(0, 1, 0.0))
    }
}
