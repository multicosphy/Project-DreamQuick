package com.dreamquick.core.embedding

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.sqrt

/**
 * One CPU session for an already verified, immutable MiniLM pack. Construct, use and
 * close off the UI thread. The caller serializes heavy work with speech recognition.
 */
class MiniLmEngine(modelDir: File) : Closeable {
    private val tokenizer = MiniLmTokenizer.load(File(modelDir, "tokenizer.json"))
    private val environment = OrtEnvironment.getEnvironment()
    private val session = OrtSession.SessionOptions().use { options ->
        options.setInterOpNumThreads(1)
        options.setIntraOpNumThreads(2)
        options.setCPUArenaAllocator(false)
        options.setMemoryPatternOptimization(false)
        options.addConfigEntry("session.intra_op.allow_spinning", "0")
        options.addConfigEntry("session.inter_op.allow_spinning", "0")
        environment.createSession(File(modelDir, "model_qint8_arm64.onnx").absolutePath, options)
    }
    private var closed = false

    /** Includes the two boundary tokens, before truncation. */
    fun tokenCount(text: String): Int = tokenizer.encode(text, truncate = false).size

    @Synchronized
    fun embed(text: String): FloatArray {
        check(!closed) { "Embedding session is closed" }
        val ids = tokenizer.encode(text)
        require(ids.size > 2) { "Cannot embed empty text" }
        val shape = longArrayOf(1, ids.size.toLong())
        fun tensor(data: LongArray) = OnnxTensor.createTensor(environment, LongBuffer.wrap(data), shape)

        // A single unpadded sequence includes <s> and </s> in the mean, as in the
        // reference attention-mask pooling. All ONNX handles have a bounded lifetime.
        tensor(ids).use { tokens ->
            tensor(LongArray(ids.size) { 1L }).use { mask ->
                tensor(LongArray(ids.size)).use { types ->
                    val inputs = mapOf("input_ids" to tokens, "attention_mask" to mask, "token_type_ids" to types)
                    session.run(inputs).use { result ->
                        val hidden = result.get("last_hidden_state").get() as OnnxTensor
                        return poolAndNormalize(hidden.floatBuffer, ids.size)
                    }
                }
            }
        }
    }

    @Synchronized
    override fun close() {
        if (!closed) {
            closed = true
            session.close()
        }
    }

    companion object {
        const val DIMENSIONS = 384
        const val MAX_TOKENS = 128
    }
}

/** L2(mean(tokens)) equals L2(sum(tokens)) for a single nonempty unpadded sequence. */
internal fun poolAndNormalize(hidden: FloatBuffer, count: Int): FloatArray {
    require(count in 1..MiniLmEngine.MAX_TOKENS && hidden.remaining() == count * MiniLmEngine.DIMENSIONS)
    val sum = DoubleArray(MiniLmEngine.DIMENSIONS)
    repeat(count) {
        for (d in sum.indices) sum[d] += hidden.get().toDouble()
    }
    val norm = sqrt(sum.sumOf { it * it })
    check(norm.isFinite() && norm > 0.0) { "Invalid embedding norm" }
    return FloatArray(sum.size) { (sum[it] / norm).toFloat() }
}
