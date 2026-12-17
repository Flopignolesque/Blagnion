package fr.scodocprime.app.ui

import kotlin.math.exp
import kotlin.math.sqrt

class ElasticRibbon(val strands: Int, val nodes: Int) {
    private val size = strands * (nodes + 1)
    private val dx = FloatArray(size)
    private val dy = FloatArray(size)
    private val vx = FloatArray(size)
    private val vy = FloatArray(size)
    private val restX = FloatArray(size)
    private val restY = FloatArray(size)
    private var pending = 0f
    private var grabX = 0f
    private var grabY = 0f

    var grabbed = -1
        private set
    var stretch = 0f
        private set

    private fun at(s: Int, j: Int) = s * (nodes + 1) + j

    fun setRest(s: Int, j: Int, x: Float, y: Float) {
        val i = at(s, j)
        restX[i] = x
        restY[i] = y
    }

    fun x(s: Int, j: Int): Float = restX[at(s, j)] + smooth(dx, s, j)
    fun y(s: Int, j: Int): Float = restY[at(s, j)] + smooth(dy, s, j)

    private fun smooth(a: FloatArray, s: Int, j: Int): Float {
        fun v(k: Int) = a[at(s, k.coerceIn(0, nodes))]
        return (v(j - 2) + 4f * v(j - 1) + 6f * v(j) + 4f * v(j + 1) + v(j + 2)) / 16f
    }

    fun tryGrab(px: Float, py: Float, margin: Float): Boolean {
        if (grabbed >= 0) return true
        var best = -1
        var bestD = Float.MAX_VALUE
        for (j in 2..nodes - 2) {
            val ax = x(0, j)
            val ay = y(0, j)
            val bx = x(strands - 1, j) - ax
            val by = y(strands - 1, j) - ay
            val len = (bx * bx + by * by).coerceAtLeast(1f)
            val u = (((px - ax) * bx + (py - ay) * by) / len).coerceIn(0f, 1f)
            val ex = px - ax - u * bx
            val ey = py - ay - u * by
            val d = ex * ex + ey * ey
            if (d < bestD) {
                bestD = d
                best = j
            }
        }
        if (best < 0 || bestD > margin * margin) return false
        grabbed = best
        val m = at(strands / 2, best)
        grabX = px - restX[m] - dx[m]
        grabY = py - restY[m] - dy[m]
        return true
    }

    fun release() {
        grabbed = -1
    }

    fun pluck(px: Float, py: Float, radius: Float, speed: Float) {
        for (s in 0 until strands) for (j in 1 until nodes) {
            val i = at(s, j)
            val ex = restX[i] + dx[i] - px
            val ey = restY[i] + dy[i] - py
            val d = sqrt(ex * ex + ey * ey).coerceAtLeast(1f)
            val g = exp(-d * d / (radius * radius)) * speed
            vx[i] += ex / d * g
            vy[i] += ey / d * g
        }
    }

    fun step(dt: Float, px: Float, py: Float) {
        pending = (pending + dt).coerceAtMost(0.1f)
        while (pending >= STEP) {
            pending -= STEP
            substep(px, py)
        }
        val m = strands / 2
        var max = 0f
        for (j in 0..nodes) {
            val i = at(m, j)
            max = maxOf(max, dx[i] * dx[i] + dy[i] * dy[i])
        }
        stretch = sqrt(max)
    }

    private fun substep(px: Float, py: Float) {
        for (s in 0 until strands) {
            val spread = 1f + 0.16f * (s / (strands - 1f) - 0.5f)
            val damp = 1f - DAMPING * STEP
            for (j in 1 until nodes) {
                val i = at(s, j)
                vx[i] = (vx[i] + (TENSION * (dx[i - 1] - 2f * dx[i] + dx[i + 1]) - RETURN * spread * dx[i]) * STEP) * damp
                vy[i] = (vy[i] + (TENSION * (dy[i - 1] - 2f * dy[i] + dy[i + 1]) - RETURN * spread * dy[i]) * STEP) * damp
            }
            for (j in 1 until nodes) {
                val i = at(s, j)
                dx[i] += vx[i] * STEP
                dy[i] += vy[i] * STEP
            }
        }
        if (grabbed < 0) return
        val mid = at(strands / 2, grabbed)
        val tx = px - grabX - restX[mid]
        val ty = py - grabY - restY[mid]
        for (s in 0 until strands) for (k in -2..2) {
            val j = grabbed + k
            if (j !in 1 until nodes) continue
            val i = at(s, j)
            val pull = if (k == 0) 1f else if (k == 1 || k == -1) 0.96f else 0.86f
            val nx = dx[i] + (tx * pull - dx[i]) * FOLLOW
            val ny = dy[i] + (ty * pull - dy[i]) * FOLLOW
            vx[i] = (nx - dx[i]) / STEP * 0.25f
            vy[i] = (ny - dy[i]) / STEP * 0.25f
            dx[i] = nx
            dy[i] = ny
        }
    }

    private companion object {
        const val STEP = 1f / 240f
        const val TENSION = 3600f
        const val RETURN = 110f
        const val DAMPING = 3.2f
        const val FOLLOW = 0.16f
    }
}
