(()=>{
const $=id=>document.getElementById(id),buttons=[...document.querySelectorAll('[data-network-mode]')];
const words={en:{title:'Network mode',auto:'Auto',lan:'Online',hotspot:'Hotspot',connected:'Internet/LAN connected',offline:'No upstream network',hint:'Auto keeps an existing Wi-Fi or Ethernet connection, and starts a hotspot only when offline.',switching:'Switching network… Use the remote to choose home Wi-Fi.'},zh:{title:'网络模式',auto:'自动',lan:'联网',hotspot:'热点',connected:'已连接 Wi-Fi/网线',offline:'当前没有上游网络',hint:'自动模式会保留已有 Wi-Fi 或网线；只有离线时才创建热点。',switching:'正在切换网络，请用遥控器选择家庭 Wi-Fi。'}};
const lang=()=>document.documentElement.lang.startsWith('zh')?'zh':'en';
function paint(s){const t=words[lang()];$('networkTitle').textContent=t.title;$('networkHint').textContent=t.hint;$('networkStatus').textContent=s.connected?t.connected:t.offline;buttons.forEach(b=>{b.textContent=t[b.dataset.networkMode];b.classList.toggle('active',b.dataset.networkMode===s.mode)})}
async function refresh(){try{paint(await fetch('/api/network',{cache:'no-store'}).then(r=>r.json()))}catch(e){}}
buttons.forEach(b=>b.onclick=async()=>{const mode=b.dataset.networkMode,t=words[lang()];buttons.forEach(x=>x.classList.toggle('active',x===b));if(mode==='lan')$('networkStatus').textContent=t.switching;try{const r=await fetch('/api/network/mode',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({mode})});if(r.ok)paint(await r.json())}catch(e){}});
setInterval(refresh,2500);refresh();
})();
