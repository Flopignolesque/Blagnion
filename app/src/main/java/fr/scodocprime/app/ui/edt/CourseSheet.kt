package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.edt.Course
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.Tutor
import fr.scodocprime.app.edt.courseTypeLabel
import fr.scodocprime.app.edt.formatLongDay
import fr.scodocprime.app.edt.formatTime
import fr.scodocprime.app.edt.tutorName

/** Détail d'un cours ; prof, salle, groupe et module ouvrent leur emploi du temps. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CourseSheet(course: Course, tutors: Map<String, Tutor>, onClose: () -> Unit, onTimetable: (Target) -> Unit, onLister: (Target) -> Unit) {
    val c = course
    val muted = EdtPalette.muted(LocalEdtDark.current)
    val rooms = c.room?.split('+') ?: emptyList()
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        EdtSurface(Modifier) {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 32.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${courseTypeLabel(c.type)} · ${c.moduleAbbrev}", color = muted, fontSize = 13.sp)
                Text(c.moduleName.ifEmpty { c.moduleAbbrev }, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text("${formatLongDay(c.date)}, ${formatTime(c.start)}–${formatTime(c.end)}", color = muted)

                @Composable
                fun line(label: String, content: @Composable () -> Unit) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text(label, color = muted, modifier = Modifier.width(84.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { content() }
                    }
                }

                @Composable
                fun link(text: String, onClick: () -> Unit) {
                    Text(
                        text, color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable(onClick = onClick),
                    )
                }

                line("Prof") {
                    if (c.tutors.isEmpty()) Text("—")
                    for (t in c.tutors) link(tutorName(tutors[t], t)) { onTimetable(Target.Tutor(t)) }
                }
                line("Salle") {
                    if (rooms.isEmpty()) Text("Distanciel")
                    for (r in rooms) link(r) { onTimetable(Target.Room(r)) }
                }
                line("Groupes") {
                    for (g in c.groups) link(g.name) { onTimetable(Target.Group(g.key)) }
                }
                line("Module") {
                    if (c.moduleAbbrev.isNotEmpty()) {
                        link(c.moduleAbbrev) { onTimetable(Target.Module(c.moduleAbbrev)) }
                        link("Prochains cours") { onLister(Target.Module(c.moduleAbbrev)) }
                    } else Text("—")
                }
                line("Type") { Text(c.type) }
            }
        }
    }
}
