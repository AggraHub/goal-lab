@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package dev.littleoften

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter

@Composable fun LogSheet(run:GoalRun,initialDay:Long,today:Long,busy:Boolean,onDismiss:()->Unit,onSave:(String,Long,String)->Unit) {
 var day by rememberSaveable{mutableStateOf(initialDay)}
 var taskId by rememberSaveable{mutableStateOf(run.tasks.first().id)}
 var note by rememberSaveable{mutableStateOf("")}
 var chooseDay by remember{mutableStateOf(false)}
 ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
  Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal=24.dp).padding(bottom=32.dp)) {
   Heading("A little progress.",size=30);Space(8)
   Muted("Choose what you did. Every action counts.");Space(20)
   OutlinedButton(onClick={chooseDay=true},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Icon(Icons.Outlined.CalendarToday,null);Spacer(Modifier.width(12.dp));Text(if(day==today) "Today · ${fullDate(day)}" else fullDate(day))}
   Space(20)
   run.tasks.forEach{task->
    Surface(onClick={taskId=task.id},shape=RoundedCornerShape(14.dp),color=if(taskId==task.id)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.fillMaxWidth().padding(bottom=8.dp)) {
     Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
      RadioButton(selected=taskId==task.id,onClick=null)
      Column(Modifier.weight(1f).padding(horizontal=12.dp)){Text(task.name,style=MaterialTheme.typography.titleMedium);Muted(if(run.entries.any{it.day==day&&it.taskId==task.id}) "Repeat today" else "First on this day",size=12)}
      Text("+${run.nextPoints(task.id,day)} pts",color=MaterialTheme.colorScheme.primary)
     }
    }
   }
   Space(12)
   OutlinedTextField(value=note,onValueChange={note=it.take(300)},modifier=Modifier.fillMaxWidth(),label={Text("A note, if you'd like")},minLines=2,maxLines=4,supportingText={Text("${note.length}/300")},keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences))
   Space(20)
   PrimaryButton("Save entry · +${run.nextPoints(taskId,day)} pts",enabled=!busy&&run.canLog(day,today),onClick={onSave(taskId,day,note)},icon=Icons.Outlined.Check)
  }
 }
 if(chooseDay) DayPicker(day,{chooseDay=false},{day=it;chooseDay=false},min=run.start,max=minOf(today,run.end))
}
@Composable fun DaySheet(run:GoalRun,day:Long,today:Long,onDismiss:()->Unit,onAdd:()->Unit,onRemove:(LogEntry)->Unit,onNote:(LogEntry,String)->Unit) {
 var noteEntry by remember{mutableStateOf<LogEntry?>(null)}
 var note by remember{mutableStateOf("")}
 val entries=run.entries.filter{it.day==day}.sortedByDescending{it.order}
 ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
  Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=24.dp).padding(bottom=32.dp)) {
   Heading(if(day==today) "Today, a little at a time." else fullDate(day),size=28)
   Space(8);Muted("${pointText(run.dayPoints(day))} · ${entries.size} ${if(entries.size==1) "entry" else "entries"}")
   Space(24)
   if(entries.isEmpty()) {Muted(if(run.canLog(day,today)) "No entries on this day. You can add something you forgot to log." else "No entries on this day.");Space(24)}
   entries.forEach{entry->
    val task=run.tasks.first{it.id==entry.taskId}
    Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.padding(bottom=12.dp)) {
     Column(Modifier.padding(16.dp)) {
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {Text(task.name,style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f));Spacer(Modifier.width(12.dp));Text("+${run.pointsFor(entry)} pts",color=MaterialTheme.colorScheme.primary)}
      Space(6)
      Muted("Logged ${Instant.ofEpochMilli(entry.createdAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, HH:mm"))}",size=12)
      if(entry.note.isNotBlank()){Space(12);Text(entry.note,style=MaterialTheme.typography.bodyMedium)}
      if(!run.ended(today)) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
       TextButton(onClick={noteEntry=entry;note=entry.note}){Text("Edit note")}
       IconButton(onClick={onRemove(entry)}){Icon(Icons.Outlined.DeleteOutline,"Remove ${task.name} entry")}
      }
     }
    }
   }
   if(run.canLog(day,today)) {Space(12);PrimaryButton("Add an entry",onAdd,icon=Icons.Outlined.Add)}
  }
 }
 if(noteEntry!=null) AlertDialog(onDismissRequest={noteEntry=null},title={Text("Edit note")},text={OutlinedTextField(value=note,onValueChange={note=it.take(300)},label={Text("Note")},minLines=2,maxLines=5,supportingText={Text("${note.length}/300")})},confirmButton={TextButton(onClick={onNote(noteEntry!!,note);noteEntry=null}){Text("Save note")}},dismissButton={TextButton(onClick={noteEntry=null}){Text("Cancel")}})
}
