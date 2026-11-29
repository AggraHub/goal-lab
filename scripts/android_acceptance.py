"""End-to-end checks against the installed debug app. --fresh clears ONLY Little Often's test journal."""
import os,re,subprocess,time,sys
from pathlib import Path
from xml.etree import ElementTree as ET
from datetime import date
ADB=str(Path(os.environ.get('ANDROID_HOME',str(Path.home()/'Android/Sdk')))/'platform-tools/adb')
APP='dev.littleoften.app'
ROOT=Path(__file__).resolve().parents[1]
SHOTS=ROOT/'screenshots/current'
def adb(*args): return subprocess.check_output([ADB,*args],stderr=subprocess.STDOUT)
def tree():
    adb('shell','uiautomator','dump','/sdcard/little-often-test.xml')
    return ET.fromstring(adb('shell','cat','/sdcard/little-often-test.xml'))
def nodes(): return list(tree().iter('node'))
def bounds(n): return list(map(int,re.findall(r'\d+',n.get('bounds'))))
def click(n):
    x,y,x2,y2=bounds(n)
    assert x2>x and y2>y,n.attrib
    adb('shell','input','tap',str((x+x2)//2),str((y+y2)//2));time.sleep(.35)
def find(text=None,desc=None,prefix=None):
    for n in nodes():
        if (text is not None and n.get('text')==text) or (desc is not None and n.get('content-desc')==desc) or (prefix is not None and n.get('text','').startswith(prefix)):
            return n
    raise AssertionError(f'Not visible: {text or desc or prefix}')
def tap(text=None,desc=None,prefix=None):click(find(text,desc,prefix))
def exists(text):return any(n.get('text')==text for n in nodes())
def expect(text):assert exists(text),text
def scroll(up=True):adb('shell','input','swipe','540','1750' if up else '650','540','650' if up else '1750','350');time.sleep(.3)
def seek(text):
    for _ in range(8):
        if exists(text):return
        scroll()
    raise AssertionError(text)
def top():
    for _ in range(4):scroll(False)
def field(label,value):
    root=tree()
    n=next(n for n in root.iter('node') if n.get('class')=='android.widget.EditText' and any(c.get('text')==label for c in n.iter('node')))
    click(n)
    adb('shell','input','keyevent','123',*(['67']*(len(n.get('text',''))+2)))
    adb('shell','input','text',value.replace(' ','%s'))
    adb('shell','input','keyevent','4');time.sleep(.3)
def shot(name):
    SHOTS.mkdir(parents=True,exist_ok=True)
    (SHOTS/f'{name}.png').write_bytes(adb('exec-out','screencap','-p'))
def launch():adb('shell','am','start','-W','-n',APP+'/.MainActivity');time.sleep(.7)
def main():
    if '--fresh' in sys.argv:
        adb('shell','run-as',APP,'id') # Refuse to clear a non-debuggable app.
        adb('shell','pm','clear',APP)
    launch()
    if exists('Continue without an account'):tap('Continue without an account') # builds with a built-in sync server open on login
    expect('Create your goal');shot('welcome')
    tap('Create your goal')
    tap('Continue');expect('Give your goal a name.')
    field('Goal name','Read with intention')
    shot('onboarding-focus')
    tap('Continue');expect('Task name')
    field('Task name','Reading session')
    shot('onboarding-scoring')
    tap('Continue');expect('Custom dates')
    shot('onboarding-period')
    tap('Start this run')
    expect('Read with intention');expect('Reading session · +2 pts')
    shot('progress-empty')
    tap('Reading session · +2 pts');expect('Reading session · +1 pts')
    tap('Reading session · +1 pts');tap('Reading session · +1 pts')
    # These are actual persisted UI entries, not seeded screenshots.
    expect('4 points gathered. 36 points to your target.')
    adb('shell','am','force-stop',APP);launch()
    expect('4 points gathered. 36 points to your target.')
    shot('progress')
    print('PASS onboarding, validation, first/repeat scoring, and process restart',flush=True)
    tap('Runs');expect('In progress');shot('runs-active')
    tap('Settings');tap('Appearance');tap('Dark');time.sleep(.5);shot('settings-dark')
    tap('Appearance');tap('Light')
    top();shot('settings')
    tap('Edit goal');expect('Goal name');tap('Continue')
    expect("Scoring stays fixed for this run because you've already logged entries. Set new rules when you start your next run.")
    shot('locked-scoring')
    print('PASS navigation, appearance, and immutable scoring after logging',flush=True)

if __name__=="__main__": main()
