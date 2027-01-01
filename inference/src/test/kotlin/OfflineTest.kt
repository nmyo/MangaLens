package io.github.nmyo.mangalens

import java.io.File
import java.nio.channels.FileChannel
import kotlin.test.*

class OfflineTest {
    @Test fun translate() {
        val base = File("../app/build/generated/offlineAssets/models/sakura")
        val bpe = SakuraBpe(base.resolve("tokens.bin").inputStream())
        val engine = SakuraEngine(bpe) { name ->
            base.resolve("i8/$name.onnx").inputStream().channel.use {
                it.map(FileChannel.MapMode.READ_ONLY, 0, it.size())
            }
        }
        for (line in File("../build/fixtures.tsv").readLines()) {
            val (text, expected) = line.split('\t')
            assertEquals(expected, bpe.encode(text).joinToString(","))
        }
        assertFailsWith<IllegalArgumentException> { bpe.encode(" ") }
        val sample = "今日はいい天気ですね。"
        val translation = engine.translate(sample)
        println("$sample → $translation")
        assertTrue(translation.contains("天"))
        assertEquals(translation, engine.translate(sample))
    }
}
