"""Entry management, large text, and clean first-launch checks on the acceptance journal."""
from android_acceptance import *

def seek_day(points):
    for _ in range(6):
        day=next((n for n in nodes() if n.get('content-desc','').endswith(f': {points} points')),None)
        if day is not None:click(day);return
        scroll()
    raise AssertionError('Calendar day not found')

def main():
    adb('shell','am','force-stop',APP);launch()
    expect('4 points gathered. 46 points to your target.')
    seek_day(4)
    tap('Edit note');field('Note','A thoughtful chapter');tap('Save note');expect('A thoughtful chapter')
    shot('day-entries')
    remove=[n for n in nodes() if n.get('content-desc')=='Remove Reading session entry']
    click(remove[-1]) # Delete the first logged entry, promoting the next to +2.
    expect('Entry removed. Daily points updated.')
    tap('Undo')
    adb('shell','input','keyevent','4') if exists('Today, a little at a time.') else None
    top();expect('4 points gathered. 46 points to your target.')
    shot('progress')
    print('PASS optimized APK launch, note editing, first-entry removal, and Undo',flush=True)
    original=adb('shell','settings','get','system','font_scale').decode().strip()
    try:
        adb('shell','settings','put','system','font_scale','1.4');time.sleep(.8)
        shot('progress-large-text')
        tap('Settings');expect('Appearance');shot('settings-large-text')
    finally:
        adb('shell','settings','put','system','font_scale',original);time.sleep(.8)
    print('PASS large text navigation; original font scale restored',flush=True)
    top();seek('Delete all data');tap('Delete all data');expect('Delete your journal?')
    # Cancel once to ensure the destructive action doesn't happen on opening the dialog.
    tap('Keep it');tap('Progress');expect('4 points gathered. 46 points to your target.')
    tap('Settings');seek('Delete all data');tap('Delete all data');tap('Delete all data')
    expect('Create your goal');shot('welcome')
    adb('shell','am','force-stop',APP);launch();expect('Create your goal')
    print('PASS delete confirmation/cancellation, clean reset, and persisted first-launch state',flush=True)
if __name__=='__main__':main()
