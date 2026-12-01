(()=>{
const $=id=>document.getElementById(id);
const words={en:{title:'Software update',current:'Current version',check:'Check for updates',download:'Download update',install:'Install update',idle:'Ready',checking:'Checking for updates…',latest:'Already up to date',available:'New version available',downloading:'Downloading update…',ready:'Update verified and ready to install',installing:'Opening Android installer…',failed:'Update failed'},zh:{title:'软件更新',current:'当前版本',check:'检查更新',download:'下载更新',install:'安装更新',idle:'准备就绪',checking:'正在检查更新…',latest:'已是最新版本',available:'发现新版本',downloading:'正在下载更新…',ready:'更新包已验证，可以安装',installing:'正在打开 Android 安装页面…',failed:'更新失败'}};
const lang=()=>document.documentElement.lang.startsWith('zh')?'zh':'en';
async function api(path,body){const r=await fetch(path,{method:body?'POST':'GET',headers:body?{'content-type':'application/json'}:{},body:body?JSON.stringify(body):undefined,cache:'no-store'}),j=await r.json();if(!r.ok)throw new Error(j.error||r.status);return j}
function paint(s){const t=words[lang()],title=$('updateTitle'),current=$('updateCurrent'),check=$('checkUpdate'),download=$('downloadUpdate'),install=$('installUpdate'),statusNode=$('updateStatus'),progress=$('updateProgress');if(!title&&!current&&!check&&!download&&!install&&!statusNode&&!progress)return;if(title)title.textContent=t.title;if(current)current.textContent=`${t.current}: ${s.currentVersion||'—'} (${s.currentVersionCode||'—'})`;if(check)check.textContent=t.check;if(download)download.textContent=t.download;if(install)install.textContent=t.install;let status=t[s.phase]||s.phase||t.idle;if(s.versionName&&['available','downloading','ready'].includes(s.phase))status+=` · ${s.versionName}`;if(s.message&&s.phase==='failed')status+=` — ${s.message}`;if(statusNode)statusNode.textContent=status;if(progress){progress.hidden=s.phase!=='downloading';progress.value=s.progress||0}if(download)download.hidden=s.phase!=='available'&&s.phase!=='failed';if(install)install.hidden=s.phase!=='ready'}
function showError(e){const status=$('updateStatus');if(status)status.textContent=location.protocol==='file:'?'Open this page from the projector Wi-Fi address to check updates.':e.message}
async function refresh(){try{paint(await api('/api/update'))}catch(e){showError(e)}}
const check=$('checkUpdate'),download=$('downloadUpdate'),install=$('installUpdate');
if(check)check.onclick=async()=>{try{paint(await api('/api/update/check',{}))}catch(e){showError(e)}};
if(download)download.onclick=async()=>{try{paint(await api('/api/update/download',{}))}catch(e){showError(e)}};
if(install)install.onclick=async()=>{try{paint(await api('/api/update/install',{}))}catch(e){showError(e)}};
if(location.protocol!=='file:'){setInterval(refresh,1000);refresh();}
})();
