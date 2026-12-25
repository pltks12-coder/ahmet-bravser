from pathlib import Path
import tempfile,subprocess
src=Path('app/src/main/java/com/ahmet/bravser/MediaProbe.java').read_text().split('"""')[1].replace('\\\\','\\')
html='''<!doctype html><meta http-equiv="Content-Security-Policy" content="media-src 'none'"><base href="https://media.example/demo/"><video style="width:300px;height:220px" preload="none"><source src="a.mp4" label="720p"><source src="a480.webm" label="480p"></video><video data-src="movie.m3u8"></video><a href="file.mov">Film</a><script type="application/ld+json">{"@type":"VideoObject","contentUrl":"film.mp4"}</script><div id="root"></div>
<script>
document.querySelector('#root').attachShadow({mode:'open'}).innerHTML='<video src="shadow.mp4" preload="none"></video>';
const r=(function(){const HIT=true,FULL=false,RX=.1,RY=.1;
'''+src+'''
})();
document.body.innerText=JSON.stringify(r);
if(r[0].choices.length===2&&r.length===5&&r[0].selected&&r[0].choices[0].q==='720p'&&r[0].choices[1].q==='480p')document.title='PASS';
</script>'''
with tempfile.TemporaryDirectory() as d:
    f=Path(d)/'probe.html';f.write_text(html)
    result=subprocess.check_output(['google-chrome','--headless','--disable-gpu','--window-size=400,800','--user-data-dir='+d+'/profile','--dump-dom',f.as_uri()],text=True,timeout=25)
    print(result[-1000:]);assert '<title>PASS</title>' in result
    print('PASS: Chrome video scan, long-press target and 2 quality options')
