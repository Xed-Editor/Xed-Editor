package com.rk.ai.chat

import com.rk.ai.provider.AiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatModelPickerTest {
    private val model = AiModel(id = "standard", providerId = "local", displayName = "Standard")

    @Test
    fun `saved catalog model keeps its label without a duplicate`() {
        assertEquals(listOf(model), listOf(model).withSavedModel("local", "standard"))
    }

    @Test
    fun `saved custom ID is selectable even without a catalog`() {
        val choice = emptyList<AiModel>().withSavedModel("local", "custom").single()
        assertEquals("local", choice.providerId)
        assertEquals("custom", choice.id)
    }

    @Test
    fun `blank selection leaves catalog defaults intact`() {
        assertTrue(emptyList<AiModel>().withSavedModel("local", "").isEmpty())
        assertEquals(listOf(model), listOf(model).withSavedModel("local", " "))
    }
}
