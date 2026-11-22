package dev.littleoften

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable fun SettingsScreen(data:JournalData,today:Long,onPreferences:(Preferences)->Unit,onEdit:()->Unit,onEnd:()->Unit,onBackup:()->Unit,onRestore:()->Unit,onCsv:()->Unit,onReset:()->Unit) {
 var appearance by remember{mutableStateOf(false)}
 var privacy by remember{mutableStateOf(false)}
 val preferences=data.preferences
 val run=data.active(today)
 PageColumn {
  Space(16)
  Heading("Make it yours.",size=32);Space(12)
  Muted("A few thoughtful settings. Everything else can stay simple.")
  Space(32)
  if(run!=null) {
   Heading("Your goal",size=24);Space(16)
   Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
    Column(Modifier.padding(20.dp)) {
     Text(run.title,style=MaterialTheme.typography.titleMedium)
     Space(6);Muted("${run.target} points · ${periodLabel(run)}",size=13)
     Space(16)
     run.tasks.forEach{RuleLine(it);Space(12)}
     OutlinedButton(onClick=onEdit,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Icon(Icons.Outlined.Edit,null);Spacer(Modifier.width(8.dp));Text("Edit goal")}
     TextButton(onClick=onEnd,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(if(today<run.start) "Cancel scheduled run" else "End this run",color=MaterialTheme.colorScheme.error)}
    }
   }
   Space(32)
  }
  Heading("Everyday preferences",size=24);Space(12)
  SettingRow(Icons.Outlined.Palette,"Appearance",when(preferences.appearance){"light"->"Light";"dark"->"Dark";else->"Follow system"},{appearance=true})
  SettingToggle(Icons.Outlined.CalendarViewWeek,"Week starts on Monday",if(preferences.mondayFirst) "Monday through Sunday" else "Sunday through Saturday",preferences.mondayFirst){onPreferences(preferences.copy(mondayFirst=it))}
  SettingToggle(Icons.Outlined.TouchApp,"Haptic feedback","A gentle confirmation when you log",preferences.haptics){onPreferences(preferences.copy(haptics=it))}
  Space(28);Heading("Your journal",size=24);Space(12)
  SettingRow(Icons.Outlined.FileDownload,"Save a backup","All runs, entries, notes, and settings",onBackup)
  SettingRow(Icons.Outlined.FileUpload,"Restore a backup","Replace this journal with a saved backup",onRestore)
  SettingRow(Icons.Outlined.TableChart,"Export entries as CSV","A spreadsheet-friendly copy of your entries",onCsv,enabled=data.runs.any{it.entries.isNotEmpty()})
  SettingRow(Icons.Outlined.Lock,"Privacy & storage","Local by design",{privacy=true})
  Space(24);HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant);Space(12)
  SettingRow(Icons.Outlined.DeleteOutline,"Delete all data","Remove this journal and start fresh",onReset,danger=true)
  Space(28)
  Muted("Little Often",size=14);Muted("Version 1.0 · A little, often.",size=12)
 }
 if(appearance) AlertDialog(onDismissRequest={appearance=false},title={Text("Appearance")},text={Column{
  listOf("system" to "Follow system","light" to "Light","dark" to "Dark").forEach{(id,label)->
   Row(Modifier.fillMaxWidth().clickable{onPreferences(preferences.copy(appearance=id));appearance=false}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){RadioButton(selected=preferences.appearance==id,onClick=null);Spacer(Modifier.width(12.dp));Text(label)}
  }
 }},confirmButton={TextButton(onClick={appearance=false}){Text("Done")}})
 if(privacy) AlertDialog(onDismissRequest={privacy=false},title={Text("Your journal is yours")},text={Text("Little Often stores your journal on this device using Android DataStore. There are no accounts, ads, analytics, or network permissions.\n\nBackups and CSV exports only leave the app when you save them with Android's file picker. Keep a backup before changing phones or uninstalling.\n\nDays follow your device's local date. Existing entries keep their chosen day if you travel. Each task's first-score rule resets at local midnight.")},confirmButton={TextButton(onClick={privacy=false}){Text("Got it")}})
}
@Composable private fun SettingRow(icon:ImageVector,title:String,summary:String,onClick:()->Unit,enabled:Boolean=true,danger:Boolean=false) {
 val color=if(danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
 Row(Modifier.fillMaxWidth().clipForClick().clickable(enabled=enabled,onClick=onClick).padding(vertical=18.dp,horizontal=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
  Icon(icon,null,tint=if(enabled) color else MaterialTheme.colorScheme.outline)
  Column(Modifier.weight(1f)){Text(title,color=if(enabled) color else MaterialTheme.colorScheme.outline,style=MaterialTheme.typography.bodyLarge);Space(4);Muted(summary,size=12)}
  Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,tint=MaterialTheme.colorScheme.outline,modifier=Modifier.size(20.dp))
 }
}
private fun Modifier.clipForClick()=this.clip(RoundedCornerShape(12.dp))
@Composable private fun SettingToggle(icon:ImageVector,title:String,summary:String,checked:Boolean,onChecked:(Boolean)->Unit) {
 Row(Modifier.fillMaxWidth().padding(vertical=14.dp,horizontal=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
  Icon(icon,null,tint=MaterialTheme.colorScheme.onSurface)
  Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.bodyLarge);Space(4);Muted(summary,size=12)}
  Switch(checked=checked,onCheckedChange=onChecked,modifier=Modifier.semanticsLabel(title))
 }
}
private fun Modifier.semanticsLabel(label:String)=this.then(Modifier.semantics{contentDescription=label})
