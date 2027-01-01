package io.github.nmyo.mangalens

import ai.onnxruntime.*
import java.nio.ByteBuffer
import java.nio.LongBuffer

class SakuraEngine(private val bpe: SakuraBpe, private val model: (String) -> ByteBuffer) {
    private val env = OrtEnvironment.getEnvironment()
    private fun ids(values: LongArray) = OnnxTensor.createTensor(env, LongBuffer.wrap(values), longArrayOf(1, values.size.toLong()))
    private fun zeros(vararg shape: Long) = OnnxTensor.createTensor(env,
        ByteBuffer.allocateDirect(4 * shape.fold(1L, Long::times).toInt()), shape, OnnxJavaType.FLOAT)

    fun translate(text: String, checkpoint: () -> Unit = {}): String {
        val tokens = bpe.encode(text)
        val size = tokens.size
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(3)
            options.setInterOpNumThreads(1)
            fun session(name: String) = env.createSession(model(name), options)
            checkpoint()
            val encoded = session("encoder").use { encoder ->
                ids(tokens).use { input ->
                    ids(LongArray(size) { 1L }).use { mask ->
                        encoder.run(mapOf("input_ids" to input, "attention_mask" to mask))
                    }
                }
            }
            val kv = encoded.use {
                checkpoint()
                session("cross_kv").use { cross ->
                    cross.run(mapOf("encoder_hidden_states" to (it[0] as OnnxTensor)))
                }
            }
            kv.use {
                checkpoint()
                session("decoder_step").use { decoder ->
                    val mask = OnnxTensor.createTensor(env, ByteBuffer.wrap(ByteArray(size) { 1 }),
                        longArrayOf(1, 1, 1, size.toLong()), OnnxJavaType.BOOL)
                    mask.use {
                        // Model-specific dimensions checked against i8/config.json at build time.
                        zeros(12, 1, 3, 1792).use { conv ->
                            zeros(12, 1, 24, 128, 64).use { ssm ->
                                return generate(decoder, kv, mask, conv, ssm, checkpoint)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun generate(decoder: OrtSession, kv: OrtSession.Result, mask: OnnxTensor,
                         conv: OnnxTensor, ssm: OnnxTensor, checkpoint: () -> Unit): String {
        val inputs = mutableMapOf("all_k_enc" to kv[0] as OnnxTensor, "all_v_enc" to kv[1] as OnnxTensor,
            "cross_mask" to mask, "all_conv_states" to conv, "all_ssm_states" to ssm)
        var previous: OrtSession.Result? = null
        val output = mutableListOf<Int>()
        var token = 1L
        try {
            repeat(128) {
                checkpoint()
                val next = ids(longArrayOf(token)).use { current ->
                    inputs["dec_token_id"] = current
                    decoder.run(inputs)
                }
                previous?.close()
                previous = next
                val logits = requireNotNull((next[0] as OnnxTensor).floatBuffer)
                var best = Float.NEGATIVE_INFINITY
                for (i in 0 until logits.limit()) {
                    val score = logits.get(i)
                    if (score > best) { best = score; token = i.toLong() }
                }
                check(best.isFinite()) { "模型输出异常" }
                if (token == 2L) return bpe.decode(output).also { check(it.isNotBlank()) { "未生成译文" } }
                output.add(token.toInt())
                // Keep native state tensors alive until the next run finishes.
                inputs["all_conv_states"] = next[1] as OnnxTensor
                inputs["all_ssm_states"] = next[2] as OnnxTensor
            }
            return bpe.decode(output) + "…（达到长度上限，请分段翻译）"
        } finally {
            previous?.close()
        }
    }
}
