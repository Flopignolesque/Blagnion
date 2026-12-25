package fr.scodocprime.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

@Composable
fun ThemeDecoration(deco: Deco) {
    when (deco) {
        Deco.Casino -> CasinoCoins(Modifier.fillMaxSize())
        Deco.Kawaii -> KawaiiBackground(Modifier.fillMaxSize())
        else -> {}
    }
}

@Composable
private fun CasinoCoins(modifier: Modifier) {
    val p by loop(7000, "coins")
    val coins = remember { List(16) { Triple(Random.nextFloat(), Random.nextFloat(), 0.5f + Random.nextFloat()) } }
    Canvas(modifier) {
        val step = 48f * density / 2
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) 0f else step / 2
            while (x < size.width) {
                drawCircle(Color(0x14FFC94A), 2.5f, Offset(x, y))
                x += step
            }
            y += step / 2
            row++
        }
        coins.forEach { (x0, y0, s) ->
            val cy = ((y0 + p * s) % 1f) * (size.height + 80f) - 40f
            val cx = x0 * size.width
            val r = 9f * s * density / 2
            val squash = kotlin.math.abs(cos((p * 6 + x0 * 10) * PI.toFloat()))
            drawOval(Color(0x99FFC94A), Offset(cx - r * squash, cy - r), Size(2 * r * squash + 1f, 2 * r))
            drawOval(Color(0xCCB8860B), Offset(cx - r * squash, cy - r), Size(2 * r * squash + 1f, 2 * r), style = Stroke(2f))
        }
    }
}
