package com.omega.autoplay

import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.nio.Buffer
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Buffer.rewind()/position() have covariant overrides in newer JDKs; calling them on the Buffer type keeps old Android happy.
fun Buffer.rw() {
    this.rewind()
}

/** One captured screen frame: RGBA bytes, width, height and the uptime (ms) when it was captured. */
class Frame(val w: Int, val h: Int, val px: ByteArray, val t: Long)

class EngineResult(val data: FloatArray, val shape: IntArray)

/** Small CPU TFLite runner, used only for the generic pre-label detector (person / car / airplane) bundled in the app. */
class TfliteEngine(model: ByteArray, threads: Int, @Suppress("UNUSED_PARAMETER") gpu: Boolean) : AutoCloseable {
    private val interp: Interpreter
    val inW: Int
    val inH: Int
    val nhwc: Boolean
    val outShapeStatic: IntArray
    private val inBuf: ByteBuffer
    private val outBuf: ByteBuffer

    init {
        val mb = ByteBuffer.allocateDirect(model.size).order(ByteOrder.nativeOrder())
        mb.put(model)
        mb.rw()
        val o = Interpreter.Options()
        o.setNumThreads(threads)
        interp = Interpreter(mb, o)
        val it0 = interp.getInputTensor(0)
        val s = it0.shape()
        val chLast = s.size == 4 && s[3] == 3
        val chFirst = s.size == 4 && s[1] == 3
        if (!chLast && !chFirst) throw IllegalArgumentException("شكل الدخل غير مدعوم: " + s.joinToString("x"))
        nhwc = chLast
        if (it0.dataType() != DataType.FLOAT32) throw IllegalArgumentException("النموذج int8 غير مدعوم")
        if (interp.outputTensorCount != 1) throw IllegalArgumentException("النموذج فيه أكتر من خرج، غير مدعوم")
        inH = if (chLast) s[1] else s[2]
        inW = if (chLast) s[2] else s[3]
        val ot = interp.getOutputTensor(0)
        if (ot.dataType() != DataType.FLOAT32) throw IllegalArgumentException("خرج النموذج مش float32")
        outShapeStatic = ot.shape()
        inBuf = ByteBuffer.allocateDirect(4 * inW * inH * 3).order(ByteOrder.nativeOrder())
        outBuf = ByteBuffer.allocateDirect(ot.numBytes()).order(ByteOrder.nativeOrder())
    }

    fun run(input: FloatArray): EngineResult {
        inBuf.rw()
        inBuf.asFloatBuffer().put(input)
        inBuf.rw()
        outBuf.rw()
        interp.run(inBuf, outBuf)
        outBuf.rw()
        val out = FloatArray(outBuf.capacity() / 4)
        outBuf.asFloatBuffer().get(out)
        return EngineResult(out, outShapeStatic)
    }

    override fun close() {
        try { interp.close() } catch (_: Throwable) { }
    }
}
