package dev.littleoften

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp

@Composable fun RunsScreen(data:JournalData,today:Long,onOpen:(String)->Unit,onStart:()->Unit) {
 val active=data.active(today)
 val archived=data.runs.filter{it.ended(today)}.sortedByDescending{it.lastDay}
 PageColumn {
  Space(16);Heading("Every chapter\nbelongs here.",size=34);Space(12)
  Muted("A record of what you made time for. Each run starts fresh.")
  Space(32)
  if(active!=null){Heading("In progress",size=24);Space(16);RunCard(active,today,{onOpen(active.id)});Space(32)}
  Heading("Past runs",size=24);Space(16)
  if(archived.isEmpty()) {
   InfoNote("Your completed runs will appear here. Finish at your own pace; there's no streak to protect.")
  } else archived.forEach{run->RunCard(run,today,{onOpen(run.id)});Space(12)}
  if(active==null){Space(28);PrimaryButton("Start a new run",onStart,icon=Icons.Outlined.Add)}
 }
}
@Composable private fun RunCard(run:GoalRun,today:Long,onClick:()->Unit) {
 Surface(onClick=onClick,shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
  Column(Modifier.fillMaxWidth().padding(20.dp)) {
   Row(verticalAlignment=Alignment.CenterVertically) {Text(run.title,modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleLarge);Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,tint=MaterialTheme.colorScheme.primary)}
   Space(8);Muted(periodLabel(run),size=12);Space(20)
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {Text("${run.total} / ${run.target} points",color=MaterialTheme.colorScheme.primary);Muted(when{run.total>=run.target->"Target reached";run.closed!=null->"Ended early";run.ended(today)->"Ended";today<run.start->"Scheduled";else->"In progress"},size=12)}
   Space(12)
   LinearProgressIndicator(progress={(run.total.toFloat()/run.target).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
  }
 }
}
@Composable fun NoActiveRun(latest:GoalRun?,onStart:()->Unit,onOpen:()->Unit) {
 PageColumn {
  Space(40)
  Icon(if(latest==null) Icons.Outlined.Spa else Icons.Outlined.AutoStories,null,Modifier.size(40.dp),tint=MaterialTheme.colorScheme.primary)
  Space(28)
  Heading(if(latest==null) "A little space\nfor a new goal." else "A chapter\nto keep.",size=40)
  Space(20)
  Muted(if(latest==null) "Choose one focus and give it a little of your time." else "${latest.title}\nYou gathered ${pointText(latest.total)} toward your ${latest.target}-point goal. Those efforts belong to this run.",size=16)
  Space(32)
  PrimaryButton(if(latest==null) "Create a goal" else "Start a new run",onStart,icon=Icons.Outlined.Add)
  if(latest!=null){Space(12);OutlinedButton(onClick=onOpen,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Look back at this run")}}
  Space(32);Muted("A fresh start means a fresh score. No points carry over.")
 }
}
