import http.server as h,threading,subprocess,tempfile,os,time
from pathlib import Path
base=Path.cwd()
import re, sys
target = sys.argv[1] if len(sys.argv)>1 else 'webapp'
if target not in ('webapp','web'):raise ValueError('expected web or webapp')
suite = sys.argv[2] if len(sys.argv)>2 else 'review'
scripts = {'review':'web-review.js','checklist':'web-checklist.js','presets':'presets-review.js'}
if suite not in scripts: raise ValueError('expected review, checklist or presets')
os.chdir(target)
results=[]
class Handler(h.SimpleHTTPRequestHandler):
 def log_message(self,*args):pass
 def do_GET(self):
  if self.path=='/fixture':
   self.send_response(200);self.end_headers();self.wfile.write((base/'test/sample-java.meowtu').read_bytes());return
  if self.path=='/frame':
   self.send_response(200);self.send_header('content-type','text/html');self.end_headers()
   self.wfile.write(('<body style="margin:0"><iframe style="border:0" src="/qa" width="%s" height="%s"></iframe>'%tuple(size.split(','))).encode());return
  if self.path!='/qa':return super().do_GET()
  src=Path('index.html').read_text(encoding='utf8').replace('</body>',"<script>"+(base/'test'/scripts[suite]).read_text(encoding='utf8')+"\n</script><script>const sendResult=()=>{if(document.body.dataset.result)fetch('/done',{method:'POST',body:document.body.dataset.result});};new MutationObserver(sendResult).observe(document.body,{attributes:true,attributeFilter:['data-result']});sendResult()</script></body>")
  self.send_response(200);self.send_header("content-type","text/html;charset=utf-8");self.end_headers();self.wfile.write(src.encode())
 def do_POST(self):
  if self.path!='/done':return self.send_error(404)
  result=self.rfile.read(int(self.headers['Content-Length'])).decode()
  print(result,flush=True)
  results.append(result)
  self.send_response(200);self.end_headers();done.set()
srv=h.ThreadingHTTPServer(('127.0.0.1',0),Handler)
threading.Thread(target=srv.serve_forever,daemon=True).start()
for size in ['1300,900','390,844','720,420']:
 done=threading.Event()
 with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as tmp:
  proc=subprocess.Popen([r'C:\Program Files\Google\Chrome\Application\chrome.exe','--headless','--disable-background-networking','--no-first-run','--disable-extensions','--user-data-dir='+tmp,'--window-size='+size,'http://127.0.0.1:%s/frame'%srv.server_port],stderr=subprocess.DEVNULL,creationflags=subprocess.CREATE_NO_WINDOW)
  if not done.wait(30):print('timeout',proc.poll())
  if proc.poll()==None:proc.terminate()
  proc.wait()
 if not done.is_set():break

srv.shutdown()
def passed(result):
 return bool(re.fullmatch(r'QA \d+ passed 0 failed \d+x\d+',result)) if suite=='checklist' else result.startswith('PASS ')

if len(results)!=3 or not all(passed(result) for result in results):sys.exit(1)
