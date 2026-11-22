"""Continue acceptance on the journal created by android_acceptance.py."""
from android_acceptance import *
import json
from datetime import datetime

def field_n(label,value,index=0):
    matches=[n for n in tree().iter('node') if n.get('class')=='android.widget.EditText' and any(c.get('text')==label for c in n.iter('node'))]
    n=matches[min(index,len(matches)-1)];click(n);adb('shell','input','keyevent','123',*(['67']*(len(n.get('text',''))+2)));adb('shell','input','text',value.replace(' ','%s'));adb('shell','input','keyevent','4');time.sleep(.3)

def picker_day(day):
    current=datetime.strptime(adb('shell','date','+%Y-%m-%d').decode().strip(),'%Y-%m-%d')
    suffix=f'{current.strftime("%B")} {day}, {current.year}'
    click(next(n for n in nodes() if n.get('text','').endswith(suffix)))

def main():
    name=f'Little-Often-{adb("shell","date","+%Y-%m-%d").decode().strip()}.json'
    if '--from-restore' not in sys.argv:
        if '--from-backup' not in sys.argv and '--from-date' not in sys.argv:
            adb('shell','am','force-stop',APP);launch()
            tap('Settings');tap('Appearance');tap('Dark');shot('settings-dark')
            adb('shell','am','force-stop',APP);launch()
            tap('Settings');expect('Dark');tap('Appearance');tap('Light');top();shot('settings')
            tap('Edit goal');field('Point target','50');tap('Continue')
            expect("Scoring stays fixed for this run because you've already logged entries. Set new rules when you start your next run.")
            edits=[n for n in nodes() if n.get('class')=='android.widget.EditText']
            assert edits and all(n.get('enabled')=='false' for n in edits)
            shot('locked-scoring');tap('Continue');tap('Save changes')
            print('PASS appearance persists, score rules locked, target editable',flush=True)
            seek('Save a backup');tap('Save a backup');time.sleep(.5)
        if '--from-date' not in sys.argv:
            tap('SAVE');time.sleep(.8)
            name=f'Little-Often-{adb("shell","date","+%Y-%m-%d").decode().strip()}.json'
            raw=adb('shell','cat','/sdcard/Download/'+name).decode()
            data=json.loads(raw);assert data['format']=='little-often-journal';assert data['runs'][0]['target']==50;assert len(data['runs'][0]['entries'])==3
            (ROOT/'build'/'acceptance-backup.json').write_text(raw)
            top();tap('End this run');tap('End run')
            expect('A chapter\nto keep.');shot('run-ended')
            tap('Runs');expect('Ended early');shot('runs-archived')
            tap('Progress');tap('Start a new run');field('Goal name','Keep creating');tap('Continue')
            field('Task name','Sketching session');tap('Add another task')
            seek('Task 2');field_n('Task name','Share a sketch',1)
            field_n('First / day','3',1);field_n('Each repeat','0',1)
            tap('Continue')
            tap(prefix='Starts ')
        picker_day(1);tap('Choose date');tap('Start this run')
        expect('0 points gathered. 50 points to your target.')
        tap('Log an action');expect('Sketching session');shot('log-action')
        field("A note, if you'd like",'A quiet start');tap('Save entry · +2 pts')
        tap('Log an action');tap('Share a sketch');tap('Save entry · +3 pts')
        tap('Log an action');tap('Share a sketch');tap('Save entry · +0 pts')
        expect('5 points gathered. 45 points to your target.')
        tap('Log an action');tap(prefix='Today · ');picker_day(2);tap('Choose date');tap('Save entry · +2 pts')
        expect('7 points gathered. 43 points to your target.');shot('progress-custom')
        scroll();shot('calendar-custom');scroll();shot('distribution-custom');top()
        print('PASS end/archive, fresh run, custom start date, multiple tasks, zero repeats, backdating and notes',flush=True)
        tap('Settings');seek('Restore a backup');tap('Restore a backup');time.sleep(.5)
    tap(name);expect('Restore this backup?');shot('restore-confirmation');tap('Replace & restore')
    expect('4 points gathered. 46 points to your target.')
    tap('Settings');seek('Export entries as CSV');tap('Export entries as CSV');tap('SAVE');time.sleep(.8)
    csvname=f'Little-Often-entries-{adb("shell","date","+%Y-%m-%d").decode().strip()}.csv'
    csv=adb('shell','cat','/sdcard/Download/'+csvname).decode();assert 'Reading session' in csv;assert len(csv.strip().splitlines())==4
    print('PASS Android file picker backup, replacement restore, and CSV export',flush=True)
    tap('Progress')
if __name__=='__main__':main()
