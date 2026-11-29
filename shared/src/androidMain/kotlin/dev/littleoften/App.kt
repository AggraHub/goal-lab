@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package dev.littleoften

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.*
import androidx.lifecycle.compose.*
import androidx.navigation.compose.*
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.time.*

@Composable fun App(repository:JournalRepository,updater:AppUpdater?=null) {
 val state by repository.state.collectAsStateWithLifecycle()
 val data=state.data
 val dark=when(data?.preferences?.appearance){"light"->false;"dark"->true;else->isSystemInDarkTheme()}
 val context=LocalContext.current
 val view=LocalView.current
 SideEffect {
  val window=(context as? Activity)?.window
  if(window!=null) WindowCompat.getInsetsController(window,view).apply{isAppearanceLightStatusBars=!dark;isAppearanceLightNavigationBars=!dark}
 }
 LittleOftenTheme(dark) {
  Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
   val session by repository.session.collectAsStateWithLifecycle()
   val scope=rememberCoroutineScope()
   val current=session
   if(current==null) Box(Modifier.fillMaxSize()) // still loading: don't flash the main screen before the login screen
   else if(current.needsLogin) LoginScreen(repository.builtInUrl,state.data?.onboarded==true,{url,user,password,create->repository.login(url,user,password,create)}){scope.launch{repository.skipLogin()}}
   else JournalApp(repository,state,updater,startOnTogether=current.account!=null)
  }
 }
}
@Composable private fun JournalApp(repository:JournalRepository,state:StoreState,updater:AppUpdater?,startOnTogether:Boolean) {
 // Together is the main page for people with an account; without one it would only ask them to log in.
 val start=remember{if(startOnTogether) "together" else "home"}
 val context=LocalContext.current
 val scope=rememberCoroutineScope()
 val snackbar=remember{SnackbarHostState()}
 val haptic=LocalHapticFeedback.current
 var busy by remember{mutableStateOf(false)}
 var today by remember{mutableStateOf(todayDay())}
 val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
 DisposableEffect(lifecycle) {
  val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME)today=todayDay()}
  lifecycle.lifecycle.addObserver(observer)
  onDispose{lifecycle.lifecycle.removeObserver(observer)}
 }
 LaunchedEffect(Unit){while(true){delay(30_000);today=todayDay()}}
 // Pick up changes from other devices: on every return to the app, then every two minutes while it's visible.
 LaunchedEffect(lifecycle){lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){while(true){repository.requestSync();delay(120_000)}}}
 val account by repository.account.collectAsStateWithLifecycle()
 var showUpdate by remember{mutableStateOf(false)}
 val updateState by (updater?.state?:remember{kotlinx.coroutines.flow.MutableStateFlow<UpdateState>(UpdateState.Idle)}).collectAsStateWithLifecycle()
 val syncStatus by repository.syncStatus.collectAsStateWithLifecycle()
 fun message(text:String,action:String?=null,undo:(suspend()->Unit)?=null) {
  scope.launch {
   snackbar.currentSnackbarData?.dismiss()
   if(snackbar.showSnackbar(text,actionLabel=action,withDismissAction=true,duration=if(action==null) SnackbarDuration.Short else SnackbarDuration.Long)==SnackbarResult.ActionPerformed) {
    try{undo?.invoke()}catch(e:Exception){if(e is CancellationException)throw e;snackbar.showSnackbar("That change could not be saved. Try again.")}
   }
  }
 }
 fun perform(block:suspend()->Unit) {
  if(busy)return
  scope.launch {busy=true;try{block()}catch(e:Exception){if(e is CancellationException)throw e;message(e.message?.takeIf{it.length<180}?:"Your change could not be saved. Please try again.")}finally{busy=false}}
 }
 // Once a day on launch: offer a newer release from GitHub.
 LaunchedEffect(updater){updater?.check()?.let{release->message("Version ${release.version} is available","Update"){showUpdate=true}}}
 var importText by remember{mutableStateOf<String?>(null)}
 var confirmation by remember{mutableStateOf<String?>(null)}
 var deleteRun by remember{mutableStateOf<String?>(null)}
 var forceLogout by remember{mutableStateOf(false)}
 val backup=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
  if(uri!=null) perform {
   val snapshot=repository.state.value.data?:error("Your journal is still loading. Please try again.")
   withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri,"wt")?.bufferedWriter()?.use{it.write(JournalJson.encodeToString(snapshot))}?:error("This location could not be written to. Choose another folder.")}
   message("Backup saved")
  }
 }
 val csv=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){uri->
  if(uri!=null) perform {
   val snapshot=repository.state.value.data?:error("Your journal is still loading. Please try again.")
   withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri,"wt")?.bufferedWriter()?.use{it.write(exportCsv(snapshot))}?:error("This location could not be written to.")}
   message("Entries exported")
  }
 }
 val restore=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  if(uri!=null) perform {
   val raw=withContext(Dispatchers.IO){readBackup(context,uri)}
   decodeBackup(raw,today)
   importText=raw
  }
 }
 val nav=rememberNavController()
 val backStack by nav.currentBackStackEntryAsState()
 val route=backStack?.destination?.route?:"home"
 val data=state.data
 val active=data?.active(today)
 val main=route in listOf("home","together","runs","settings")
 val onboarding=data?.onboarded==false
 var dayRunId by rememberSaveable{mutableStateOf<String?>(null)}
 var selectedDay by rememberSaveable{mutableStateOf<Long?>(null)}
 var logRunId by rememberSaveable{mutableStateOf<String?>(null)}
 var logDay by rememberSaveable{mutableStateOf<Long?>(null)}
 fun goHome(){nav.navigate("home"){popUpTo(start){inclusive=start=="home"};launchSingleTop=true}}
 fun newRun(){nav.navigate("setup")}
 fun doLog(run:GoalRun,taskId:String,day:Long,note:String="") {
  perform {
   val result=repository.log(run.id,taskId,day,note)
   if(data?.preferences?.haptics==true)haptic.performHapticFeedback(HapticFeedbackType.LongPress)
   logRunId=null;logDay=null
   message("Entry saved · +${pointText(result.second)}","Undo"){repository.removeEntry(run.id,result.first)}
  }
 }
 Scaffold(
  contentWindowInsets=WindowInsets(0),
  topBar={
   if(data!=null&&!(onboarding&&route=="home")&&route!in listOf("setup","edit")) {
    PageBar(when(route){"home"->"Little Often";"together"->"Together";"runs"->"Your runs";"settings"->"Settings";else->"Run details"},if(!main) ({nav.popBackStack()}) else null) {
     if(route=="home"&&active!=null) IconButton(onClick={nav.navigate("edit")}){Icon(Icons.Outlined.Tune,"Edit goal")}
     if(route=="run/{id}") IconButton(onClick={deleteRun=backStack?.arguments?.getString("id")}){Icon(Icons.Outlined.DeleteOutline,"Delete run")}
    }
   }
  },
  bottomBar={
   if(data!=null&&main) Column {
    if(route=="home"&&active!=null&&active.canLog(today,today)) {
     Surface(color=MaterialTheme.colorScheme.background) {
      Row(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
       val task=active.tasks.singleOrNull()
       PrimaryButton(if(task==null) "Log an action" else "${task.name} · +${active.nextPoints(task.id,today)} pts",onClick={if(task==null){logRunId=active.id;logDay=today}else doLog(active,task.id,today)},modifier=Modifier.weight(1f),enabled=!busy,icon=Icons.Outlined.Add)
       FilledTonalIconButton(onClick={logRunId=active.id;logDay=today},enabled=!busy,modifier=Modifier.size(52.dp)){Icon(Icons.Outlined.EditCalendar,"Choose a day or add a note")}
      }
     }
    }
    NavigationBar(containerColor=MaterialTheme.colorScheme.surfaceContainerLow) {
     listOf(Triple("together","Together",Icons.Outlined.Groups),Triple("home","Progress",Icons.Outlined.Insights),Triple("runs","Runs",Icons.Outlined.AutoStories),Triple("settings","Settings",Icons.Outlined.Settings)).forEach{(destination,label,icon)->
      NavigationBarItem(selected=route==destination,onClick={nav.navigate(destination){popUpTo(start){saveState=true};launchSingleTop=true;restoreState=true}},icon={Icon(icon,null)},label={Text(label)})
     }
    }
   }
  },
  snackbarHost={SnackbarHost(snackbar)}
 ) { padding ->
  when {
   state.error!=null -> Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.Center){Column(Modifier.padding(32.dp)){Heading("Let's reopen your journal.");Space(16);Muted(state.error);Space(24);PrimaryButton("Try again",{repository.retry()});Space(12);OutlinedButton(onClick={restore.launch(arrayOf("application/json","text/plain","application/octet-stream"))},modifier=Modifier.fillMaxWidth()){Text("Restore a backup")};TextButton(onClick={confirmation="reset"}){Text("Start fresh")}}}
   data==null -> Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
   else -> NavHost(navController=nav,startDestination=start,modifier=Modifier.padding(padding).consumeWindowInsets(padding)) {
    composable("home") {
     if(!data.onboarded) Box(Modifier.safeDrawingPadding()){WelcomeScreen(if(account==null) ({scope.launch{repository.showLogin()}}) else null){newRun()}}
     else if(active!=null) ProgressScreen(active,today,data.preferences){day->dayRunId=active.id;selectedDay=day}
     else {val latest=data.runs.maxByOrNull{it.lastDay};NoActiveRun(latest,{newRun()},{latest?.let{nav.navigate("run/${it.id}")}})}
    }
    composable("together"){TogetherScreen(repository,account,{scope.launch{repository.showLogin()}}){text,action,onAction->message(text,action,onAction)}}
    composable("runs"){RunsScreen(data,today,{nav.navigate("run/$it")},{newRun()})}
    composable("settings") {
     SettingsScreen(data,today,{prefs->perform{repository.setPreferences(prefs,data.preferences)}},{nav.navigate("edit")},{confirmation="end"},{backup.launch("Little-Often-${LocalDate.now()}.json")},{restore.launch(arrayOf("application/json","text/plain","application/octet-stream"))},{csv.launch("Little-Often-entries-${LocalDate.now()}.csv")},{confirmation="reset"},
      account=account,syncStatus=syncStatus,
      onLogin={scope.launch{repository.showLogin()}},
      onLogout={perform{try{repository.logout(force=false)}catch(e:SyncException){forceLogout=true}}},
      onRelogin={password->perform{repository.relogin(password);message("Logged in again")}},
      onSyncNow={perform{repository.syncNow();message("Journal synced")}},
      version=updater?.currentVersion?:"",updates=updater?.takeIf{it.enabled}?.let{updateSummary(it,updateState)},onUpdates={showUpdate=true})
    }
    composable("setup") {
     SetupScreen(null,data.runs.maxByOrNull{it.lastDay},busy,{nav.popBackStack()}){run->perform{repository.saveRun(run,false);goHome();message("Your new run is ready")}}
    }
    composable("edit") {
     if(active!=null) SetupScreen(active,null,busy,{nav.popBackStack()}){run->perform{repository.saveRun(run,true);nav.popBackStack();message("Goal updated")}}
     else LaunchedEffect(Unit){nav.popBackStack()}
    }
    composable("run/{id}"){entry->
     val run=data.runs.firstOrNull{it.id==entry.arguments?.getString("id")}
     if(run!=null) ProgressScreen(run,today,data.preferences){day->dayRunId=run.id;selectedDay=day}
     else PageColumn{Space(32);Heading("This run is no longer here.");Space(16);PrimaryButton("Back to runs",{nav.popBackStack()})}
    }
   }
  }
 }
 if(confirmation!=null) {
  val ending=confirmation=="end"
  val scheduled=ending&&active!=null&&today<active.start
  AlertDialog(onDismissRequest={confirmation=null},title={Text(if(ending){if(scheduled) "Cancel this run?" else "End this run?"}else "Delete your journal?")},text={Text(if(ending){if(scheduled) "This scheduled run will be removed. You can create a new run whenever you're ready." else "Your progress will be saved in Runs as it stands. You can start fresh whenever you're ready; points won't carry over."} else "All goals, runs, entries, and settings will be permanently removed from this device. Save a backup first if you'd like to keep them."+(if(account!=null) "\n\nYou'll be logged out. Your account keeps its copy on the server." else ""))},confirmButton={TextButton(enabled=!busy,onClick={perform{if(ending){active?.let{if(scheduled)repository.removeRun(it.id) else repository.endRun(it.id)}}else repository.reset();confirmation=null;goHome();message(if(ending) "Run ended" else "Journal cleared")}}){Text(if(ending){if(scheduled) "Cancel run" else "End run"}else "Delete all data",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={confirmation=null}){Text("Keep it")}})
 }
 if(showUpdate&&updater!=null) UpdateDialog(updater){showUpdate=false}
 if(forceLogout) AlertDialog(onDismissRequest={forceLogout=false},title={Text("Log out without syncing?")},text={Text("Your latest changes couldn't be synced to your account. If you log out now, changes made on this phone since the last sync will be lost.")},confirmButton={TextButton(enabled=!busy,onClick={perform{repository.logout(force=true);forceLogout=false}}){Text("Log out anyway",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={forceLogout=false}){Text("Stay logged in")}})
 if(deleteRun!=null) AlertDialog(onDismissRequest={deleteRun=null},title={Text("Delete this run?")},text={Text("This run and all its entries will be permanently removed. Other runs are kept.")},confirmButton={TextButton(enabled=!busy,onClick={perform{repository.removeRun(deleteRun!!);deleteRun=null;nav.popBackStack();message("Run deleted")}}){Text("Delete run",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={deleteRun=null}){Text("Cancel")}})
 if(importText!=null) AlertDialog(onDismissRequest={importText=null},title={Text("Restore this backup?")},text={Text("This will replace all runs, entries, and settings in your current journal. Save a backup of your current journal first if you want to keep it."+(if(account!=null) "\n\nYou're logged in, so your account and other devices will be updated to match this backup." else ""))},confirmButton={TextButton(enabled=!busy,onClick={perform{repository.importBackup(importText!!);importText=null;dayRunId=null;logRunId=null;goHome();message("Journal restored")}}){Text("Replace & restore")}},dismissButton={TextButton(onClick={importText=null}){Text("Cancel")}})
 val dayRun=data?.runs?.firstOrNull{it.id==dayRunId}
 if(dayRun!=null&&selectedDay!=null) DaySheet(dayRun,selectedDay!!,today,{dayRunId=null},{logRunId=dayRun.id;logDay=selectedDay;dayRunId=null},{entry->perform{repository.removeEntry(dayRun.id,entry.id);dayRunId=null;message("Entry removed. Daily points updated.","Undo"){repository.restoreEntry(dayRun.id,entry)}}},{entry,note->perform{repository.editNote(dayRun.id,entry.id,note);message("Note saved")}})
 val logRun=data?.runs?.firstOrNull{it.id==logRunId}
 if(logRun!=null&&logDay!=null&&logRun.canLog(logDay!!,today)) LogSheet(logRun,logDay!!,today,busy,{logRunId=null},{task,day,note->doLog(logRun,task,day,note)})
}
private fun readBackup(context:Context,uri:Uri):String {
 return context.contentResolver.openInputStream(uri)?.use{input->
  val output=ByteArrayOutputStream();val buffer=ByteArray(8192)
  while(true){val n=input.read(buffer);if(n<0)break;require(output.size()+n<=5_000_000){"Choose a backup smaller than 5 MB."};output.write(buffer,0,n)}
  output.toString("UTF-8")
 }?:error("This backup could not be opened.")
}
private fun exportCsv(data:JournalData):String {
 fun text(value:String):String {val safe=if(value.firstOrNull() in listOf('=','+','-','@','\t','\r')) "'$value" else value;return "\"${safe.replace("\"","\"\"")}\""}
 return buildString {
  append("Goal,Run start,Run end,Entry date,Task,Points,Note\r\n")
  data.runs.forEach{run->run.entries.sortedBy{it.order}.forEach{entry->
   append(listOf(text(run.title),dayDate(run.start).toString(),dayDate(run.lastDay).toString(),dayDate(entry.day).toString(),text(run.tasks.first{it.id==entry.taskId}.name),run.pointsFor(entry).toString(),text(entry.note)).joinToString(","));append("\r\n")
  }}
 }
}
