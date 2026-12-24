package com.modemagent.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch

class LoggerConcurrencyTest {
    @Test
    fun concurrentWritesKeepLinesWellFormed() {
        val errors = Collections.synchronizedList(ArrayList<Throwable>())
        val threadsCount = 16
        val iterations = 2_000
        val start = CountDownLatch(1)
        val threads = (1..threadsCount).map { idx ->
            Thread {
                try {
                    start.await()
                    repeat(iterations) { i -> AgentLog.i("TCONC$idx", "concurrent message $i") }
                } catch (t: Throwable) {
                    errors.add(t)
                }
            }
        }
        threads.forEach { it.start() }
        start.countDown()
        threads.forEach { it.join(30_000) }
        assertTrue("error saat logging paralel: $errors", errors.isEmpty())
        val lines = AgentLog.tail(600).filter { it.contains("| TCONC") }
        assertTrue("tidak ada log yang tercatat", lines.isNotEmpty())
        val re = Regex("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3} \\| INFO  \\| TCONC\\d+ \\| concurrent message \\d+$")
        val bad = lines.filterNot { re.matches(it) }
        assertTrue("baris log korup: ${bad.take(3)}", bad.isEmpty())
    }
}
