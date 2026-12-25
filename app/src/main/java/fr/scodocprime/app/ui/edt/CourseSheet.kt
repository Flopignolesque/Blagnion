package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.edt.Course
import fr.scodocprime.app.edt.NO_ROOM
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.Tutor
import fr.scodocprime.app.edt.courseTypeLabel
import fr.scodocprime.app.edt.formatLongDay
import fr.scodocprime.app.edt.formatTime
import fr.scodocprime.app.edt.roomParts
import fr.scodocprime.app.edt.tutorName

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CourseSheet(course: Course, tutors: Map<String, Tutor>, onClose: () -> Unit, onTimetable: (Target) -> Unit, onLister: (Target) -> Unit) {
    val c = course
    val muted = edtMuted()
    val rooms = roomParts(c.room)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = edtBackground()) {
        val half = (LocalConfiguration.current.screenHeightDp / 2).coerceAtLeast(220).dp
        EdtSurface(Modifier.fillMaxWidth(), fill = false) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = half).verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            ) {
                Text(listOf(courseTypeLabel(c.type), c.moduleAbbrev).filter { it.isNotEmpty() }.joinToString(" · "), color = muted, fontSize = 13.sp)
                Text(c.moduleName.ifEmpty { c.moduleAbbrev }, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text("${formatLongDay(c.date)}, ${formatTime(c.start)}–${formatTime(c.end)}", color = muted)

                @Composable
                fun line(label: String, content: @Composable () -> Unit) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(label, color = muted, modifier = Modifier.width(84.dp).padding(vertical = 12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { content() }
                    }
                }

                @Composable
                fun link(text: String, onClick: () -> Unit) {
                    Text(
                        text, color = edtAccent(), textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 12.dp),
                    )
                }

                line("Prof") {
                    if (c.tutors.isEmpty()) Text("—", Modifier.padding(vertical = 12.dp))
                    for (t in c.tutors) link(tutorName(tutors[t], t)) { onTimetable(Target.Tutor(t)) }
                }
                line("Salle") {
                    if (rooms.isEmpty()) Text(NO_ROOM, Modifier.padding(vertical = 12.dp))
                    for (r in rooms) link(r) { onTimetable(Target.Room(r)) }
                }
                line(if (c.groups.size > 1) "Groupes" else "Groupe") {
                    for (g in c.groups) link(g.name) { onTimetable(Target.Group(g.key)) }
                }
                line("Matière") {
                    if (c.moduleAbbrev.isNotEmpty()) {
                        link(c.moduleAbbrev) { onTimetable(Target.Module(c.moduleAbbrev)) }
                        link("Prochains cours") { onLister(Target.Module(c.moduleAbbrev)) }
                    } else Text("—", Modifier.padding(vertical = 12.dp))
                }
            }
        }
    }
}
