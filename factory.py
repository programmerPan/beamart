"""Windows factory utility: ADB transport, no signing capability or private keys."""
import concurrent.futures, datetime, json, pathlib, subprocess, sys, threading, urllib.request, urllib.error, zipfile
import tkinter as tk
from tkinter import ttk, filedialog, messagebox

ROOT=pathlib.Path(sys.executable if getattr(sys,'frozen',False) else __file__).resolve().parent
def adb(*args):
    executable=ROOT/'platform-tools'/'adb.exe'
    command=str(executable) if executable.exists() else 'adb'
    r=subprocess.run([command,*args],capture_output=True,text=True,timeout=30,creationflags=getattr(subprocess,'CREATE_NO_WINDOW',0))
    if r.returncode:raise RuntimeError(r.stderr.strip() or r.stdout.strip() or 'ADB failed')
    return r.stdout.strip()
def devices():
    rows=[line.split() for line in adb('devices').splitlines()[1:] if line.strip()]
    ready=[row[0] for row in rows if len(row)>1 and row[1]=='device']
    if not ready:raise RuntimeError('未找到可连接设备。请检查数据线、ADB 驱动，并在投影仪允许 USB 调试。')
    return ready
class Device:
    def __init__(self,serial):self.serial=serial;self.local=None
    def __enter__(self):
        for port in range(8080,8086):
            self.local=adb('-s',self.serial,'forward','tcp:0','tcp:'+str(port))
            try:self.status=self.api('/api/license');return self
            except Exception:self.close()
        raise RuntimeError('找不到授权服务。请打开离线授权测试版 App（需要 /api/license 接口）。')
    def close(self):
        if self.local:
            try:adb('-s',self.serial,'forward','--remove','tcp:'+self.local)
            finally:self.local=None
    def __exit__(self,*args):self.close()
    def api(self,path,body=None):
        request=urllib.request.Request('http://127.0.0.1:'+self.local+path,data=body,headers={'Content-Type':'application/json'})
        try:
            with urllib.request.urlopen(request,timeout=20) as r:data=json.load(r)
        except urllib.error.HTTPError as e:raise RuntimeError(e.read(4096).decode(errors='replace')) from e
        if not isinstance(data,dict):raise ValueError('接口没有返回 JSON 对象')
        return data
def collect(serial):
    with Device(serial) as d:
        request=d.api('/api/license/request')
        if not isinstance(request.get('payload'),str) or not isinstance(request.get('signature'),str):raise ValueError('无效申请格式')
        return request
def import_license(serial,licenses):
    with Device(serial) as d:
        device=d.status.get('deviceId');license=licenses.get(device)
        if d.status.get('active'):return '已激活'
        if license is None:raise ValueError('授权包没有本机许可证：'+str(device))
        d.api('/api/license/import',json.dumps(license).encode())
        if not d.api('/api/license').get('active'):raise ValueError('导入后未激活')
        return '激活成功'
def license_zip(path):
    result={}
    import base64
    with zipfile.ZipFile(path) as z:
        if len(z.infolist())>20000:raise ValueError('授权包文件数量过多')
        for entry in z.infolist():
            if entry.is_dir() or not entry.filename.lower().endswith('.json'):continue
            if entry.file_size>65536:raise ValueError('许可证文件过大')
            envelope=json.loads(z.read(entry));payload=json.loads(base64.b64decode(envelope['payload'],validate=True))
            device=payload['deviceId']
            if device in result:raise ValueError('授权包内设备重复：'+device)
            result[device]=envelope
    if not result:raise ValueError('ZIP 中没有许可证')
    return result
class App:
    def __init__(self,root):
        self.root=root;root.title('BeamArt 产线授权工具 · 离线测试版');root.geometry('850x560');self.events=__import__('queue').Queue()
        ttk.Label(root,text='先完成固件烧录并打开授权版 App，再连接 USB。此工具不签发许可证。',padding=12).pack()
        bar=ttk.Frame(root);bar.pack(fill='x',padx=12);self.buttons=[]
        for label,action in [('检查设备与激活状态',self.check),('采集申请 ZIP',self.collect),('导入授权 ZIP',self.imports)]:
            b=ttk.Button(bar,text=label,command=action);b.pack(side='left',padx=5);self.buttons.append(b)
        self.log=tk.Text(root,wrap='word');self.log.pack(fill='both',expand=True,padx=12,pady=12);self.pump()
    def pump(self):
        while not self.events.empty():
            kind,value=self.events.get()
            if kind=='log':self.log.insert('end',value+'\n');self.log.see('end')
            if kind=='done':
                for b in self.buttons:b.configure(state='normal')
        self.root.after(100,self.pump)
    def run(self,action):
        for b in self.buttons:b.configure(state='disabled')
        def work():
            try:action()
            except Exception as e:self.events.put(('log','错误：'+str(e)))
            finally:self.events.put(('done',None))
        threading.Thread(target=work,daemon=True).start()
    def batch(self,action):
        rows=[]
        with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
            jobs={pool.submit(action,s):s for s in devices()}
            for f in concurrent.futures.as_completed(jobs):
                serial=jobs[f]
                try:value=f.result();rows.append(dict(serial=serial,ok=True,result=value));self.events.put(('log',serial+'：成功 '+(value if isinstance(value,str) else '')))
                except Exception as e:rows.append(dict(serial=serial,ok=False,error=str(e)));self.events.put(('log',serial+'：失败 '+str(e)))
        reports=ROOT/'reports';reports.mkdir(exist_ok=True);report=reports/(datetime.datetime.now().strftime('%Y%m%d-%H%M%S-%f')+'.json');report.write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf-8');self.events.put(('log','报告：'+str(report)));return rows
    def check(self):
        def status(serial):
            with Device(serial) as d:return d.status
        self.run(lambda:self.batch(status))
    def collect(self):
        destination=filedialog.asksaveasfilename(defaultextension='.zip',filetypes=[('申请 ZIP','*.zip')])
        if not destination:return
        def work():
            rows=self.batch(collect);seen=set();count=0
            import base64
            with zipfile.ZipFile(destination,'w',zipfile.ZIP_DEFLATED) as z:
                for row in rows:
                    if not row['ok']:continue
                    request=row['result'];device=json.loads(base64.b64decode(request['payload']))['deviceId']
                    if device in seen:raise ValueError('设备身份重复，请检查烧录流程：'+device)
                    seen.add(device);z.writestr(device+'.json',json.dumps(request));count+=1
            self.events.put(('log','已导出 '+str(count)+' 台申请：'+destination))
        self.run(work)
    def imports(self):
        path=filedialog.askopenfilename(filetypes=[('授权 ZIP','*.zip')])
        if path:
            def work():
                licenses=license_zip(path);self.batch(lambda serial:import_license(serial,licenses))
            self.run(work)
if __name__=='__main__':App(tk.Tk()).root.mainloop()
