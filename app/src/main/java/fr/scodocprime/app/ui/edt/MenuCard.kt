package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.edt.CROUS_RESTAURANT
import fr.scodocprime.app.edt.DayMenu

private val MAIN = Regex("traditionnel|plat", RegexOption.IGNORE_CASE)

@Composable
fun MenuCard(day: DayMenu, restaurant: String = CROUS_RESTAURANT, onMore: () -> Unit) {
    val muted = EdtPalette.muted(LocalEdtDark.current)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (meal in day.meals) {
            val main = meal.sections.filter { MAIN.containsMatchIn(it.title) }
            val all = main.isEmpty()
            val shown = if (all) meal.sections else main
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🍽 $restaurant", fontWeight = FontWeight.Bold)
                Text(meal.title, color = muted)
            }
            for (s in shown) {
                if (all) Text(s.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                for (i in s.items) Text("• $i", fontSize = 14.sp)
            }
        }
        TextButton(onClick = onMore) { Text("Voir +") }
    }
}
