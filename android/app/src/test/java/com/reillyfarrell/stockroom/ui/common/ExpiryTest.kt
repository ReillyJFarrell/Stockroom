package com.reillyfarrell.stockroom.ui.common

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.TODAY
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExpiryTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `counts days while they're close, then gives the date`() {
        val days = listOf(-40L, -2, -1, 0, 1, 2, 30, 31)
        var texts = emptyList<String>()
        compose.setContent { texts = days.map { expiryText(TODAY.plusDays(it), TODAY) } }
        compose.waitForIdle()
        assertEquals(
            listOf(
                "Expired 40 days ago", "Expired 2 days ago", "Expired yesterday", "Expires today",
                "Expires tomorrow", "Expires in 2 days", "Expires in 30 days", "Expires Jan 22, 2027",
            ),
            texts,
        )
    }
}
