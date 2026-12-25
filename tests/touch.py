import subprocess as sp,re,time,xml.etree.ElementTree as ET
def adb(*args):
    return sp.check_output(['adb','shell',*map(str,args)],timeout=20).decode()
def ui():
    adb('uiautomator','dump','/sdcard/s.xml')
    tree=ET.fromstring(adb('cat','/sdcard/s.xml'))
    print([(n.get('text'),n.get('content-desc')) for n in tree.iter('node') if n.get('text') or n.get('content-desc')][:18],flush=True)
    return tree
def pos(n):
    a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')))
    return ((a+c)//2,(b+d)//2)
def tap(node):
    adb('input','tap',*pos(node))
root=ui()
tap(next(n for n in root.iter('node') if n.get('class')=='android.widget.EditText'))
time.sleep(1)
adb('input','text','http://127.0.0.1:8102/')
adb('input','keyevent',66)
time.sleep(5)
root=ui()
web=next(n for n in root.iter('node') if n.get('class')=='android.webkit.WebView')
x,y=pos(web)
adb('input','swipe',x,y,x,y,2300)
time.sleep(1)
root=ui()
labels=[n.get('text','') for n in root.iter('node')]
assert 'Videoyu indir' in labels and 'İndir' in labels and any('720p' in a for a in labels) and any('480p' in a for a in labels)
print("PASS: Android WebView long hold over link, download action and two qualities")
tap(next(n for n in root.iter('node') if n.get('text')=='İndir'))
time.sleep(2)
root=ui()
assert any('documentsui' in n.get('package','') for n in root.iter('node'))
print('PASS: Android folder picker')
