package dev.littleoften

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable fun SettingsScreen(data:JournalData,today:Long,onPreferences:(Preferences)->Unit,onEdit:()->Unit,onEnd:()->Unit,onBackup:()->Unit,onRestore:()->Unit,onCsv:()->Unit,onReset:()->Unit,account:Account?=null,syncStatus:SyncStatus=SyncStatus.Off,onLogin:()->Unit={},onLogout:()->Unit={},onRelogin:(String)->Unit={},onSyncNow:()->Unit={},version:String="",updates:String?=null,onUpdates:()->Unit={}) {
 var appearance by remember{mutableStateOf(false)}
 var accountDialog by remember{mutableStateOf(false)}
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
  SettingRow(Icons.Outlined.AccountCircle,"Account",accountSummary(account,syncStatus),{if(account==null) onLogin() else accountDialog=true})
  if(updates!=null) SettingRow(Icons.Outlined.SystemUpdate,"App updates",updates,onUpdates)
  SettingRow(Icons.Outlined.Lock,"Privacy & storage",if(account==null) "Local by design" else "Local first, synced to your account",{privacy=true})
  Space(24);HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant);Space(12)
  SettingRow(Icons.Outlined.DeleteOutline,"Delete all data","Remove this journal and start fresh",onReset,danger=true)
  Space(28)
  Muted("Little Often",size=14);Muted("Version $version · A little, often.",size=12)
 }
 if(appearance) AlertDialog(onDismissRequest={appearance=false},title={Text("Appearance")},text={Column{
  listOf("system" to "Follow system","light" to "Light","dark" to "Dark").forEach{(id,label)->
   Row(Modifier.fillMaxWidth().clickable{onPreferences(preferences.copy(appearance=id));appearance=false}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){RadioButton(selected=preferences.appearance==id,onClick=null);Spacer(Modifier.width(12.dp));Text(label)}
  }
 }},confirmButton={TextButton(onClick={appearance=false}){Text("Done")}})
 if(accountDialog&&account!=null) AccountDialog(account,syncStatus,onSyncNow,onLogout,onRelogin){accountDialog=false}
 if(privacy) AlertDialog(onDismissRequest={privacy=false},title={Text("Your journal is yours")},text={Text("Little Often stores your journal on this device using Android DataStore. There are no ads or analytics.\n\nAn account is optional. When you're logged in, your journal is sent over HTTPS to your sync server and stored under your account only; your password is never stored on this phone. Logging out or deleting all data removes the journal from this phone; your account keeps its copy.\n\nOnce a day the app asks GitHub whether a newer version has been released. Updates are only installed when you confirm them.\n\nBackups and CSV exports only leave the app when you save them with Android's file picker. Keep a backup before changing phones or uninstalling.\n\nDays follow your device's local date. Existing entries keep their chosen day if you travel. Each task's first-score rule resets at local midnight.")},confirmButton={TextButton(onClick={privacy=false}){Text("Got it")}})
}
private fun accountSummary(account:Account?,status:SyncStatus):String = when {
 account==null -> "Not logged in · Log in to sync across devices"
 status is SyncStatus.Syncing -> "${account.username} · Syncing…"
 status is SyncStatus.SessionExpired -> "${account.username} · Log in again to keep syncing"
 status is SyncStatus.Failed -> "${account.username} · ${status.message}"
 status is SyncStatus.Synced -> "${account.username} · Synced at ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(status.at))}"
 else -> "Logged in as ${account.username}"
}
@Composable private fun AccountDialog(account:Account,status:SyncStatus,onSyncNow:()->Unit,onLogout:()->Unit,onRelogin:(String)->Unit,onDismiss:()->Unit) {
 val expired=status is SyncStatus.SessionExpired
 var password by remember{mutableStateOf("")}
 AlertDialog(onDismissRequest=onDismiss,icon={Icon(Icons.Outlined.AccountCircle,null)},title={Text(account.username)},text={Column(Modifier.verticalScroll(rememberScrollState())) {
  Muted(account.url.removePrefix("https://"),size=13);Space(8)
  Text(accountSummary(account,status).substringAfter(" · ",""),style=MaterialTheme.typography.bodyMedium);Space(16)
  if(expired) {
   Text("The server ended this phone's session, for example after a password change. Enter your password to keep syncing.")
   Space(12)
   OutlinedTextField(password,{password=it},label={Text("Password")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),modifier=Modifier.fillMaxWidth())
  } else Text("Changes sync shortly after you make them, when you open the app, and when your connection comes back. Logging out removes the journal from this phone; your account keeps it.")
 }},confirmButton={
  if(expired) TextButton(enabled=password.isNotEmpty(),onClick={onRelogin(password);onDismiss()}){Text("Log in")}
  else TextButton(enabled=status!=SyncStatus.Syncing,onClick={onSyncNow();onDismiss()}){Text("Sync now")}
 },dismissButton={TextButton(onClick={onLogout();onDismiss()}){Text("Log out",color=MaterialTheme.colorScheme.error)}})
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
