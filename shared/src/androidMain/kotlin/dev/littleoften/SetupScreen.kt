@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package dev.littleoften

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import kotlinx.serialization.Serializable
import java.time.*

@Serializable data class TaskDraft(val id:String, val name:String="", val first:String="2",val repeat:String="1")
@Serializable data class SetupDraft(val title:String="",val target:String="40",val tasks:List<TaskDraft> = listOf(TaskDraft(newId())),val start:Long=todayDay(),val end:Long=LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth()).toEpochDay(),val preset:String="month")
private val DraftSaver=Saver<SetupDraft,String>(save={JournalJson.encodeToString(it)},restore={JournalJson.decodeFromString(it)})
@Composable fun WelcomeScreen(onLogin:(()->Unit)?=null,onCreate:()->Unit) {
 PageColumn {
  Space(32)
  Surface(shape=CircleShape,color=MaterialTheme.colorScheme.primaryContainer) {
   Icon(Icons.Outlined.Spa,null,Modifier.padding(18.dp).size(32.dp),tint=MaterialTheme.colorScheme.primary)
  }
  Space(36)
  Heading("A little,\noften.",size=56)
  Space(20)
  Muted("Make room for what matters,\none small action at a time.",size=18)
  Space(48)
  listOf(
   Icons.Outlined.CenterFocusStrong to ("One meaningful focus" to "Choose a goal and a finish line that fit your life."),
   Icons.Outlined.AddCircleOutline to ("Your effort, your rules" to "Decide what earns points. First actions and repeats can count differently."),
   Icons.Outlined.Insights to ("See how it adds up" to "Follow your pace, find your rhythm, and keep a record of every run.")
  ).forEach { (icon,copy) ->
   Row(Modifier.padding(bottom=28.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)) {
    Icon(icon,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(top=2.dp).size(24.dp))
    Column { Text(copy.first,style=MaterialTheme.typography.titleMedium); Space(6); Muted(copy.second) }
   }
  }
  Space(16)
  PrimaryButton("Create your goal",onCreate)
  Space(14)
  if(onLogin!=null) TextButton(onClick=onLogin,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Have an account? Log in")}
  Muted(if(onLogin!=null) "An account is optional. Without one, your journal stays on this phone." else "Just you and your progress. No account needed.",size=12)
 }
}
@Composable fun SetupScreen(existing:GoalRun?, template:GoalRun?,busy:Boolean,onBack:()->Unit,onSave:(GoalRun)->Unit) {
 val editing=existing!=null
 val locked=existing?.entries?.isNotEmpty()==true
 val seed=existing ?: template
 var draft by rememberSaveable(stateSaver=DraftSaver) { mutableStateOf(if(seed==null) SetupDraft() else SetupDraft(
  title=seed.title,target=seed.target.toString(),tasks=seed.tasks.map { TaskDraft(if(editing) it.id else newId(),it.name,it.first.toString(),it.repeat.toString()) },
  start=if(editing) seed.start else todayDay(),end=if(editing) seed.end else LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth()).toEpochDay()
 )) }
 var step by rememberSaveable { mutableStateOf(0) }
 var showErrors by rememberSaveable { mutableStateOf(false) }
 var discard by remember { mutableStateOf(false) }
 var dateField by remember { mutableStateOf<String?>(null) }
 val titleError=draft.title.trim().isEmpty() || draft.title.length>80
 val targetError=draft.target.toIntOrNull()?.let{it !in 1..1_000_000} ?: true
 val taskErrors=draft.tasks.any { it.name.isBlank() || it.name.length>60 || (it.first.toIntOrNull()?.let{v->v !in 1..10000}?:true) || (it.repeat.toIntOrNull()?.let{v->v !in 0..10000}?:true) } || draft.tasks.map{it.name.trim().lowercase()}.distinct().size!=draft.tasks.size
 val dateError=draft.end<draft.start || draft.end-draft.start>3659 || (!editing && draft.end<todayDay())
 fun back() { if(step>0) {step--;showErrors=false} else discard=true }
 BackHandler { back() }
 Scaffold(topBar={PageBar(if(editing) "Edit goal" else "A new beginning",{back()})},bottomBar={
  Surface {
   Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal=24.dp,vertical=16.dp)) {
    PrimaryButton(if(step==2) {if(editing) "Save changes" else "Start this run"} else "Continue",enabled=!busy,onClick={
     showErrors=true
     val valid=when(step) {0->!titleError&&!targetError;1->!taskErrors;else->!dateError}
     if(valid) {
      if(step<2) {step++;showErrors=false} else {
       onSave(GoalRun(existing?.id?:newId(),draft.title.trim(),draft.target.toInt(),draft.start,draft.end,draft.tasks.map{TaskRule(it.id,it.name.trim(),it.first.toInt(),it.repeat.toInt())},existing?.entries?:emptyList(),existing?.closed))
      }
     }
    })
   }
  }
 }) { padding ->
  PageColumn(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
   Space(12)
   Muted("Step ${step+1} of 3",size=12)
   Space(12)
   LinearProgressIndicator(progress={(step+1)/3f},modifier=Modifier.fillMaxWidth(),color=MaterialTheme.colorScheme.primary)
   Space(32)
   when(step) {
    0 -> {
     Heading("What will you\nmake time for?",size=34); Space(12)
     Muted("Give your goal a name that means something to you. You'll work toward one goal at a time.")
     Space(28)
     OutlinedTextField(value=draft.title,onValueChange={draft=draft.copy(title=it.take(80))},label={Text("Goal name")},placeholder={Text("e.g. Make time to read")},modifier=Modifier.fillMaxWidth(),singleLine=true,isError=showErrors&&titleError,supportingText={Text(if(showErrors&&titleError) "Give your goal a name." else "${draft.title.length}/80")},keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences,imeAction=ImeAction.Next))
     Space(16)
     OutlinedTextField(value=draft.target,onValueChange={draft=draft.copy(target=it.filter(Char::isDigit).take(7))},label={Text("Point target")},suffix={Text("points")},modifier=Modifier.fillMaxWidth(),singleLine=true,isError=showErrors&&targetError,supportingText={Text(if(showErrors&&targetError) "Use a number from 1 to 1,000,000." else "A finish line, not a daily requirement.")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number,imeAction=ImeAction.Done))
     Space(32)
     Muted("You can change the name and target during your run. Nothing carries over when it ends.")
    }
    1 -> {
     Heading("What counts\nas progress?",size=34); Space(12)
     Muted("Add the actions you'll log. Each task has its own first score each day, then the repeat score applies every time after.")
     if(locked) { Space(20); InfoNote("Scoring stays fixed for this run because you've already logged entries. Set new rules when you start your next run.") }
     Space(24)
     draft.tasks.forEachIndexed { index,task ->
      key(task.id) {
       Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(16.dp)) {
         Row(verticalAlignment=Alignment.CenterVertically) {
          Text("Task ${index+1}",style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
          if(draft.tasks.size>1&&!locked) IconButton(onClick={draft=draft.copy(tasks=draft.tasks.filterNot{it.id==task.id})}) {Icon(Icons.Outlined.Close,"Remove task ${index+1}")}
         }
         OutlinedTextField(value=task.name,onValueChange={value->draft=draft.copy(tasks=draft.tasks.map{if(it.id==task.id)it.copy(name=value.take(60)) else it})},label={Text("Task name")},placeholder={Text("e.g. Reading session")},enabled=!locked,modifier=Modifier.fillMaxWidth(),singleLine=true,keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences))
         Space(16)
         Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(value=task.first,onValueChange={v->draft=draft.copy(tasks=draft.tasks.map{if(it.id==task.id)it.copy(first=v.filter(Char::isDigit).take(5)) else it})},label={Text("First / day")},enabled=!locked,modifier=Modifier.weight(1f),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
          OutlinedTextField(value=task.repeat,onValueChange={v->draft=draft.copy(tasks=draft.tasks.map{if(it.id==task.id)it.copy(repeat=v.filter(Char::isDigit).take(5)) else it})},label={Text("Each repeat")},enabled=!locked,modifier=Modifier.weight(1f),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
         }
         Space(12)
         val first=task.first.toIntOrNull()?:0; val repeat=task.repeat.toIntOrNull()?:0
         Muted("Three logs in a day: $first + $repeat + $repeat = ${first+repeat*2} points",size=12)
        }
       }
       Space(16)
      }
     }
     if(showErrors&&taskErrors) Text("Use different task names, first scores from 1–10,000, and repeat scores from 0–10,000.",color=MaterialTheme.colorScheme.error)
     if(!locked&&draft.tasks.size<12) OutlinedButton(onClick={draft=draft.copy(tasks=draft.tasks+TaskDraft(newId()))},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {Icon(Icons.Outlined.Add,null); Spacer(Modifier.width(8.dp)); Text("Add another task")}
    }
    else -> {
     Heading("Choose your\nrunway.",size=34); Space(12)
     Muted("A month is a good starting point. A custom period works just as well.")
     Space(24)
     if(!locked) {
      listOf("month" to "This month", "thirty" to "30 days", "custom" to "Custom dates").forEach { (id,label) ->
       Row(Modifier.fillMaxWidth().selectableRow(draft.preset==id) {
        val start=todayDay()
        draft=when(id){"month"->draft.copy(preset=id,start=start,end=LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth()).toEpochDay());"thirty"->draft.copy(preset=id,start=start,end=start+29);else->draft.copy(preset=id)}
       },verticalAlignment=Alignment.CenterVertically) {
        RadioButton(selected=draft.preset==id,onClick=null)
        Spacer(Modifier.width(12.dp)); Column(Modifier.padding(vertical=16.dp)) {Text(label); if(id=="month") Muted("Today through ${shortDate(LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth()).toEpochDay())}",size=12)}
       }
      }
     }
     Space(16)
     OutlinedButton(onClick={dateField="start"},enabled=!locked,modifier=Modifier.fillMaxWidth().heightIn(min=56.dp)) {Icon(Icons.Outlined.CalendarToday,null); Spacer(Modifier.width(12.dp)); Text("Starts ${fullDate(draft.start)}")}
     Space(12)
     OutlinedButton(onClick={dateField="end"},enabled=!locked,modifier=Modifier.fillMaxWidth().heightIn(min=56.dp)) {Icon(Icons.Outlined.Event,null); Spacer(Modifier.width(12.dp)); Text("Ends ${fullDate(draft.end)}")}
     if(showErrors&&dateError) {Space(12); Text("Choose an end date on or after the start, up to 10 years away. A new run must end today or later.",color=MaterialTheme.colorScheme.error)}
     Space(28)
     InfoNote("${draft.title}\n${draft.target} points over ${(draft.end-draft.start+1).coerceAtLeast(1)} days.\nYour run will be archived when it ends. Points won't carry over.")
     if(locked) {Space(16); Muted("Dates stay fixed once entries are logged.",size=12)}
    }
   }
  }
 }
 if(discard) AlertDialog(onDismissRequest={discard=false},title={Text("Leave setup?")},text={Text("Your unsaved changes will be discarded.")},confirmButton={TextButton(onClick=onBack){Text("Discard changes")}},dismissButton={TextButton(onClick={discard=false}){Text("Keep editing")}})
 if(dateField!=null) DayPicker(if(dateField=="start")draft.start else draft.end,onDismiss={dateField=null},onSelect={day->draft=if(dateField=="start")draft.copy(start=day,preset="custom") else draft.copy(end=day,preset="custom");dateField=null})
}
@Composable fun InfoNote(text:String) {
 Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainer) {Text(text,Modifier.padding(18.dp),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
}
private fun Modifier.selectableRow(selected:Boolean,onClick:()->Unit)=this.then(Modifier.fillMaxWidth().clickable(onClick=onClick).semantics{this.selected=selected})
@Composable fun DayPicker(initial:Long,onDismiss:()->Unit,onSelect:(Long)->Unit,min:Long?=null,max:Long?=null) {
 val state=rememberDatePickerState(initialSelectedDateMillis=initial*86_400_000L,selectableDates=object:SelectableDates {
  override fun isSelectableDate(utcTimeMillis:Long):Boolean {val d=Math.floorDiv(utcTimeMillis,86_400_000L);return (min==null||d>=min)&&(max==null||d<=max)}
 })
 DatePickerDialog(onDismissRequest=onDismiss,confirmButton={TextButton(onClick={state.selectedDateMillis?.let{onSelect(Math.floorDiv(it,86_400_000L))}},enabled=state.selectedDateMillis!=null){Text("Choose date")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}}) {DatePicker(state=state)}
}
