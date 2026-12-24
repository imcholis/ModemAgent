package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TelegramRedactionTest {
    @Test
    fun redactTokenHidesSecretFromErrorText() {
        assertEquals("send failed: http://host/bot***/sendMessage", Telegram.redactToken("send failed: http://host/botabc123/sendMessage", "abc123"))
        assertEquals("no secret here", Telegram.redactToken("no secret here", ""))
        assertEquals("*** dan ***", Telegram.redactToken("abc dan abc", "abc"))
    }
}
