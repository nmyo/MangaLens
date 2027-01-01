package io.github.nmyo.mangalens

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.text.Normalizer

/** Byte-level BPE for the pinned NanoSakura tokenizer. */
class SakuraBpe(input: InputStream) {
    private val bytes = Array(65536) { ByteArray(0) }
    private val symbols = IntArray(256) { -1 }
    private val merges = HashMap<Long, Int>(90000)
    private val pattern = Regex("""'s|'t|'re|'ve|'m|'ll|'d| ?\p{L}+| ?\p{N}+| ?[^\s\p{L}\p{N}]+|\s+(?!\S)|\s+""")

    private fun key(a: Int, b: Int) = (a.toLong() shl 16) or b.toLong()

    init {
        DataInputStream(input.buffered()).use { data ->
            for (id in bytes.indices) {
                val raw = ByteArray(data.readUnsignedByte())
                data.readFully(raw)
                bytes[id] = raw
                if (raw.size == 1) symbols[raw[0].toInt() and 255] = id
            }
            repeat(data.readInt()) { rank ->
                val pair = key(data.readUnsignedShort(), data.readUnsignedShort())
                merges[pair] = (rank shl 16) or data.readUnsignedShort()
            }
            require(symbols.all { it >= 0 } && data.read() == -1)
        }
    }

    fun encode(source: String): LongArray {
        require(source.isNotBlank() && source.length <= 512) { "请输入 1–512 个字符" }
        val text = Normalizer.normalize(source.removeSuffix("<eos>"), Normalizer.Form.NFC)
        val result = mutableListOf<Long>()
        for (part in pattern.findAll(text)) {
            val ids = part.value.toByteArray().map { symbols[it.toInt() and 255] }.toMutableList()
            while (ids.size > 1) {
                var best = Long.MAX_VALUE
                var pos = -1
                for (i in 0 until ids.lastIndex) {
                    val entry = merges[key(ids[i], ids[i + 1])] ?: continue
                    val rank = (entry ushr 16).toLong()
                    if (rank < best) { best = rank; pos = i }
                }
                if (pos < 0) break
                val a = ids[pos]
                val b = ids[pos + 1]
                val merged = merges.getValue(key(a, b)) and 65535
                var i = pos
                while (i < ids.lastIndex) {
                    if (ids[i] == a && ids[i + 1] == b) {
                        ids[i] = merged
                        ids.removeAt(i + 1)
                    }
                    i++
                }
            }
            ids.forEach { result.add(it.toLong()) }
        }
        require(result.size in 1..255) { "请分段输入，每段不超过 255 个词元" }
        result.add(2L)
        return result.toLongArray()
    }

    fun decode(ids: List<Int>): String = ByteArrayOutputStream().apply {
        ids.filter { it >= 6 }.forEach { write(bytes[it]) }
    }.toString("UTF-8")
}
