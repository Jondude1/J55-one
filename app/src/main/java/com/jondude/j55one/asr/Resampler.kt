package com.jondude.j55one.asr

import kotlin.math.floor

/** Streams audio from one sample rate to another with linear interpolation. Good enough for speech models. */
class Resampler(private val inRate: Int, private val outRate: Int) {
    private val step = inRate.toDouble() / outRate
    private var t = 0.0       // the next output's position, in input samples since the start
    private var base = 0L     // the input index of x[0] in the current call
    private var prev = 0f     // the last input sample of the previous call

    fun process(x: FloatArray): FloatArray {
        if (inRate == outRate || x.isEmpty()) return x
        val end = base + x.size
        val out = FloatArray(((end - t) / step).toInt().coerceAtLeast(0) + 2)
        var n = 0
        while (true) {
            val i = floor(t).toLong()
            if (i + 1 >= end) break
            val frac = (t - i).toFloat()
            val a = if (i < base) prev else x[(i - base).toInt()]
            val b = x[(i + 1 - base).toInt()]
            if (n == out.size) break
            out[n++] = a + (b - a) * frac
            t += step
        }
        prev = x.last()
        base = end
        return out.copyOf(n)
    }
}
