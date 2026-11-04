package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AiParamsTest {

    @Test
    fun recognitionPurposesAreFullyDeterministic() {
        assertEquals(0.0, AiParams.temperature(AiPurpose.RECOGNIZE_MEAL, 0.9), 0.0)
        assertEquals(0.0, AiParams.temperature(AiPurpose.RECOGNIZE_PRODUCT, 0.9), 0.0)
        assertEquals(0.0, AiParams.temperature(AiPurpose.LOOKUP_FOOD, 0.9), 0.0)
    }

    @Test
    fun reviewStaysRestrained() {
        assertEquals(0.2, AiParams.temperature(AiPurpose.REVIEW_MEAL, 0.9), 0.0)
        assertEquals(0.2, AiParams.temperature(AiPurpose.REVIEW_DAY, 0.9), 0.0)
    }

    @Test
    fun interpretationIsClampedToItsRange() {
        assertEquals(0.2, AiParams.temperature(AiPurpose.CONSULT_NUTRITION, 0.0), 0.001)
        assertEquals(0.4, AiParams.temperature(AiPurpose.CONSULT_INGREDIENTS, 1.5), 0.001)
    }

    @Test
    fun generalConsultAllowsMoreVariation() {
        assertEquals(0.5, AiParams.temperature(AiPurpose.CONSULT_GENERAL, 0.1), 0.001)
        assertEquals(0.9, AiParams.temperature(AiPurpose.CONSULT_GENERAL, 0.9), 0.001)
    }

    @Test
    fun unknownPurposeKeepsConfiguredValue() {
        assertEquals(0.7, AiParams.temperature("something_else", 0.7), 0.0)
    }
}
