package dev.littleoften

import kotlin.test.*
import kotlinx.serialization.json.Json

class GoalTest {
 private val reading=TaskRule("read","Read",2,1)
 private val writing=TaskRule("write","Write",3,2)
 private fun run(tasks:List<TaskRule> = listOf(reading),entries:List<LogEntry> = emptyList())=GoalRun("run","Make time",40,100,129,tasks,entries)
 private fun entry(id:String,day:Long=100,task:String="read",order:Long=id.toLong())=LogEntry(id,task,day,order,0)
 @Test fun firstAndRepeatsUseConfiguredScores(){val r=run(entries=listOf(entry("1"),entry("2"),entry("3")));assertEquals(4,r.total);assertEquals(2,r.pointsFor(r.entries[0]));assertEquals(1,r.pointsFor(r.entries[1]));assertEquals(1,r.nextPoints("read",100))}
 @Test fun firstRuleResetsByDayAndTask(){val r=run(listOf(reading,writing),listOf(entry("1"),entry("2",task="write"),entry("3",101)));assertEquals(7,r.total);assertEquals(2,r.nextPoints("read",102));assertEquals(2,r.nextPoints("write",100))}
 @Test fun deletingFirstReassignsFirstAward(){val r=run(entries=listOf(entry("2"),entry("3")));assertEquals(3,r.total);assertEquals(2,r.pointsFor(r.entries[0]))}
 @Test fun zeroRepeatAndEqualScoresAreValid(){val r=run(listOf(reading.copy(repeat=0)),listOf(entry("1"),entry("2"))).validated();assertEquals(2,r.total);assertEquals(4,run(listOf(reading.copy(repeat=2)),listOf(entry("1"),entry("2"))).validated().total)}
 @Test fun distributionIncludesEmptyDaysAndFivePlus(){val logs=(1..5).map{entry(it.toString())};val r=run(entries=logs);assertEquals(6,r.total);assertEquals(listOf(2,0,0,0,0,1),r.distribution(102));assertEquals(3,r.elapsed(102))}
 @Test fun futureDaysDoNotCountAsMissedDays(){val r=run();assertEquals(0,r.elapsed(99));assertEquals(30,r.remainingDays(99));assertEquals(List(6){0},r.distribution(99));assertEquals(1,r.elapsed(100));assertEquals(30,r.remainingDays(100))}
 @Test fun finalDayCanBeLoggedAndArchivesTheNextDay(){val r=run();assertTrue(r.canLog(129,129));assertFalse(r.ended(129));assertTrue(r.ended(130));assertFalse(r.canLog(129,130));assertEquals(0,r.remainingDays(130))}
 @Test fun backdatingIsLimitedToActiveRun(){val r=run();assertTrue(r.canLog(100,105));assertFalse(r.canLog(99,105));assertFalse(r.canLog(106,105));assertFalse(r.copy(closed=104).canLog(102,105))}
 @Test fun endedEarlyUsesActualDuration(){val r=run().copy(closed=109);assertEquals(10,r.duration);assertEquals(10,r.elapsed(120));assertEquals(10,r.distribution(120)[0]);assertTrue(r.ended(109))}
 @Test fun reachedTargetNeedsNoMorePoints(){val r=run(entries=listOf(entry("1"))).copy(target=1);assertEquals(0.0,r.neededPerDay(100))}
 @Test fun freshRunsNeverInheritPoints(){val old=run(entries=listOf(entry("1"))).copy(closed=100);val next=run().copy(id="next",start=101,end=130);val data=JournalData(onboarded=true,runs=listOf(old,next)).validated(101);assertEquals(0,data.active(101)!!.total);assertEquals(2,old.total)}
 @Test fun rejectsTwoActiveRuns(){assertFailsWith<IllegalArgumentException>{JournalData(onboarded=true,runs=listOf(run(),run().copy(id="other"))).validated(100)}}
 @Test fun validatesTaskNamesAndScores(){assertFailsWith<IllegalArgumentException>{run(listOf(reading,reading.copy(id="second"))).validated()};assertFailsWith<IllegalArgumentException>{run(listOf(reading.copy(first=0))).validated()};assertFailsWith<IllegalArgumentException>{run(listOf(reading.copy(repeat=-1))).validated()}}
 @Test fun rejectsEntriesOutsideRunOrMissingTask(){assertFailsWith<IllegalArgumentException>{run(entries=listOf(entry("1",99))).validated()};assertFailsWith<IllegalArgumentException>{run(entries=listOf(entry("1",task="missing"))).validated()}}
 @Test fun backupRoundTripPreservesNotesAndPreferences(){val data=JournalData(onboarded=true,runs=listOf(run(entries=listOf(entry("1").copy(note="A good chapter.\nKeep going.")))),preferences=Preferences("dark",false,false));assertEquals(data,Json.decodeFromString<JournalData>(Json.encodeToString(data)))}
 @Test fun newerBackupVersionIsRejected(){assertFailsWith<IllegalArgumentException>{JournalData(version=2).validated(100)}}
 @Test fun refusesUnrelatedJsonBackup(){assertFailsWith<IllegalArgumentException>{decodeBackup("{}",100)}}
 @Test fun portableBackupRoundTrip(){val data=JournalData(onboarded=true,runs=listOf(run()));assertEquals(data,decodeBackup(JournalJson.encodeToString(data),100))}
 @Test fun routeUnsafeIdentifierIsRejected(){assertFailsWith<IllegalArgumentException>{run().copy(id="invalid/id").validated()}}
 @Test fun runRequiresCompletedSetup(){assertFailsWith<IllegalArgumentException>{JournalData(runs=listOf(run())).validated(100)}}
 @Test fun oneDayRunHasFinitePace(){val r=run().copy(end=100);assertEquals(40.0,r.neededPerDay(100));assertEquals(1,r.duration)}
}
