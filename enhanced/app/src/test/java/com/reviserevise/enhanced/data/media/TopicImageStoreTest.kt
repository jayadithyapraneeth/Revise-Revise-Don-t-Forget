package com.reviserevise.enhanced.data.media

import org.junit.Assert.assertEquals
import org.junit.Test

class TopicImageStoreTest {

    @Test
    fun normalizeCaption_trimsCollapsesWhitespaceAndRemovesLineBreaks() {
        assertEquals(
            "Bernoulli equation: P + 1/2 rho v^2 + rho g h = const",
            TopicImageStore.normalizeCaption("  Bernoulli equation:\n  P + 1/2 rho v^2\r\n   + rho g h = const  ")
        )
    }

    @Test
    fun normalizeCaption_returnsEmptyForBlankInput() {
        assertEquals("", TopicImageStore.normalizeCaption("   \n\t  "))
    }

    @Test
    fun normalizeCaption_clampsToMaxCaptionLength() {
        val longInput = "a".repeat(TopicImageStore.MAX_CAPTION_LENGTH + 45)
        val normalized = TopicImageStore.normalizeCaption(longInput)
        assertEquals(TopicImageStore.MAX_CAPTION_LENGTH, normalized.length)
    }
}
