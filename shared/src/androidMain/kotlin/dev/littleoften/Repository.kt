package dev.littleoften

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID

private val Context.journalStore by preferencesDataStore(name="little_often")
fun todayDay(): Long = LocalDate.now().toEpochDay()
fun newId(): String = UUID.randomUUID().toString()

data class StoreState(val data: JournalData? = null, val error: String? = null)
class JournalRepository(context: Context) {
    private val store = context.applicationContext.journalStore
    private val key = stringPreferencesKey("journal_v1")
    private val scope = CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val retries = MutableStateFlow(0)
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<StoreState> = retries.flatMapLatest {
        store.data.map { preferences ->
            val raw = preferences[key]
            StoreState(if (raw==null) JournalData() else JournalJson.decodeFromString<JournalData>(raw).validated(todayDay()))
        }.catch { emit(StoreState(error="Your journal could not be opened. Your saved file has not been changed. Try again or restore a backup.")) }
    }.stateIn(scope, SharingStarted.Eagerly, StoreState())
    fun retry() { retries.value++ }
    private suspend fun update(block: (JournalData)->JournalData) {
        store.edit { preferences ->
            val current = preferences[key]?.let { JournalJson.decodeFromString<JournalData>(it) } ?: JournalData()
            val next = block(current).validated(todayDay())
            preferences[key] = JournalJson.encodeToString(next)
        }
    }
    suspend fun saveRun(run: GoalRun, editing: Boolean) = update { data ->
        run.validated()
        if (editing) {
            val old = data.runs.first { it.id==run.id }
            require(!old.ended(todayDay())) { "This run has ended." }
            require(old.entries.isEmpty() || (old.tasks==run.tasks && old.start==run.start && old.end==run.end)) { "Scoring and dates stay fixed once entries have been logged." }
            data.copy(runs=data.runs.map { if(it.id==run.id) run.copy(entries=it.entries,closed=it.closed) else it })
        } else {
            require(data.active(todayDay())==null) { "End your current run before starting another." }
            data.copy(onboarded=true,runs=data.runs+run)
        }
    }
    suspend fun log(runId: String, taskId: String, day: Long, note: String=""): Pair<String,Int> {
        val id=newId()
        var awarded=0
        update { data ->
            require(data.runs.any { it.id==runId }) { "This run is no longer available." }
            data.copy(runs=data.runs.map { run ->
            if(run.id!=runId) run else {
                require(run.canLog(day,todayDay())) { "Choose a day within your active run, up to today." }
                require(note.length<=300)
                awarded=run.nextPoints(taskId,day)
                run.copy(entries=run.entries+LogEntry(id,taskId,day,(run.entries.maxOfOrNull{it.order}?:0)+1,System.currentTimeMillis(),note.trim()))
            }
        }) }
        return id to awarded
    }
    suspend fun removeEntry(runId:String,entryId:String) = update { data ->
        data.copy(runs=data.runs.map { if(it.id==runId) it.copy(entries=it.entries.filterNot { entry -> entry.id==entryId }) else it })
    }
    suspend fun restoreEntry(runId:String,entry:LogEntry) = update { data ->
        data.copy(runs=data.runs.map { if(it.id==runId && it.entries.none { e->e.id==entry.id }) it.copy(entries=it.entries+entry) else it })
    }
    suspend fun editNote(runId:String,entryId:String,note:String) = update { data ->
        require(note.length<=300)
        data.copy(runs=data.runs.map { run -> if(run.id==runId) run.copy(entries=run.entries.map { if(it.id==entryId) it.copy(note=note.trim()) else it }) else run })
    }
    suspend fun endRun(id:String) = update { data -> data.copy(runs=data.runs.map {
        if(it.id==id) {
            require(todayDay()>=it.start) { "A scheduled run can be deleted from Runs before it begins." }
            it.copy(closed=todayDay().coerceAtMost(it.end))
        } else it
    }) }
    suspend fun removeRun(id:String) = update { data -> data.copy(runs=data.runs.filterNot{it.id==id}) }
    suspend fun setPreferences(preferences:Preferences, previous:Preferences) = update { data ->
        val latest=data.preferences
        data.copy(preferences=latest.copy(
            appearance=if(preferences.appearance!=previous.appearance) preferences.appearance else latest.appearance,
            mondayFirst=if(preferences.mondayFirst!=previous.mondayFirst) preferences.mondayFirst else latest.mondayFirst,
            haptics=if(preferences.haptics!=previous.haptics) preferences.haptics else latest.haptics
        ))
    }
    suspend fun importBackup(raw:String) {
        require(raw.length<=5_000_000) { "Choose a backup smaller than 5 MB." }
        val data=decodeBackup(raw,todayDay())
        store.edit { it[key]=JournalJson.encodeToString(data) }
        retry()
    }
    suspend fun reset() { store.edit { it.remove(key) }; retry() }
}
