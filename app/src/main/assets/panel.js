'use strict';
const el=id=>document.getElementById(id);
let tab='device',online=false,pending=false,conversation=[];
const providers={
 OpenAI:['https://api.openai.com/v1','gpt-4o-mini'],Anthropic:['https://api.anthropic.com/v1',''],Gemini:['https://generativelanguage.googleapis.com/v1beta/openai',''],
 DeepSeek:['https://api.deepseek.com/v1','deepseek-chat'],MiniMax:['https://api.minimax.io/v1',''],智谱:['https://open.bigmodel.cn/api/paas/v4',''],OpenRouter:['https://openrouter.ai/api/v1',''],自定义:['https://','']};
function node(tag,txt){const n=document.createElement(tag);n.textContent=txt;return n;}
function clean(n){while(n.firstChild)n.removeChild(n.firstChild);}
function note(s){el('notice').textContent=s;}
function button(txt,fn){const n=node('button',txt);n.onclick=()=>run(fn);return n;}
async function run(fn){try{await fn();}catch(e){note(e.message);}}
async function api(path,data={}){
 const r=await fetch('/api/'+path,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(data)});
 const b=await r.json();if(!r.ok){if(r.status===401)connected(false);throw Error(b.error||'请求失败');}return b;
}
function connected(ok){online=ok;el('pair').hidden=ok;el('panel').hidden=!ok;el('connection').textContent=ok?'已配对':'等待配对';}
function row(target,txt,...buttons){const box=node('div','');box.className='row';box.append(node('span',txt),...buttons);target.append(box);}
function metric(label,value){const box=node('div',label);box.className='metric';box.append(node('strong',value));el('metrics').append(box);}
async function status(){const s=await api('status');connected(true);el('model').textContent=s.model;clean(el('metrics'));
 metric('运行环境','Android '+s.android+' · API '+s.api);metric('可用内存',s.memoryFreeMiB+' / '+s.memoryTotalMiB+' MiB');
 metric('可用存储',(s.diskFreeMiB/1024).toFixed(1)+' / '+(s.diskTotalMiB/1024).toFixed(1)+' GiB');metric('盒子运行时间',Math.floor(s.uptimeSeconds/3600)+' 小时 '+Math.floor(s.uptimeSeconds/60)%60+' 分');
 metric('Agent CPU · 单核',s.agentCpuPercentOneCore===null?'采样中':s.agentCpuPercentOneCore+'%');metric('局域网地址',s.address);}
async function devices(){await status();await tv();const [apps,caps,usb]=await Promise.all(['apps','capabilities','usb'].map(k=>api(k)));
 clean(el('apps'));for(const a of apps)row(el('apps'),a.label+' · '+a.package,button('启动',async()=>{await api('launch',{package:a.package});note('已提交启动请求');}),button(a.autoLaunch?'撤销 AI 启动':'允许 AI 启动',async()=>{await api('launch/grant',{package:a.package,allow:!a.autoLaunch});await devices();}));
 clean(el('caps'));for(const [k,v] of Object.entries(caps))row(el('caps'),k+' · '+(v===true?'支持':v===false?'未声明支持':v));
 el('usb').textContent=usb.length?'USB 设备 · '+usb.map(d=>d.vendor+':'+d.product).join('，'):'未发现 USB 设备';}
async function profiles(){const p=await api('profiles'),old=el('active').value;clean(el('active'));for(const name of p)el('active').append(new Option(name,name));if(p.includes(old))el('active').value=old;const backup=el('backup'),saved=backup.value;clean(backup);backup.append(new Option('不切换',''));for(const name of p)backup.append(new Option(name,name));if(p.includes(saved))backup.value=saved;}
async function tasks(){const a=await api('tasks');clean(el('tasks'));for(const t of a){const art=node('article','');art.append(node('strong',t.prompt),node('div',t.state),node('p',t.answer));if(t.state==='已完成')art.append(button('接着问',()=>{conversation=[{role:'user',content:t.prompt.slice(0,3500)},{role:'assistant',content:t.answer.slice(0,6500)}];el('prompt').focus();note('已引用这轮问答');}));el('tasks').append(art);}}
async function files(){const a=await api('files');clean(el('items'));for(const f of a)row(el('items'),f.name+' · '+f.bytes+' B',button('下载',async()=>{const r=await api('download',{name:f.name});const url=URL.createObjectURL(new Blob([Uint8Array.from(atob(r.data),c=>c.charCodeAt(0))]));const link=document.createElement('a');link.href=url;link.download=f.name;link.click();setTimeout(()=>URL.revokeObjectURL(url),30000);}),button('删除',async()=>{if(confirm('删除工作区文件“'+f.name+'”？')){await api('delete',{name:f.name,confirm:true});await files();}}));}
async function logs(){el('logs').textContent=(await api('log')).slice(-32).reverse().join('\n');}
async function show(id){if(tab==='screen'&&id!==tab)stopPreview();tab=id;for(const b of document.querySelectorAll('[data-tab]')){el(b.dataset.tab).hidden=id!==b.dataset.tab;b.setAttribute('aria-current',String(b.dataset.tab===id));}
 if(id==='system')await systemReport();if(id==='device')await devices();if(id==='assistant'){await profiles();await tasks();}if(id==='files')await files();if(id==='settings'){await logs();await schedules();}}
for(const b of document.querySelectorAll('[data-tab]'))b.onclick=()=>run(()=>show(b.dataset.tab));
el('pairForm').onsubmit=e=>{e.preventDefault();run(async()=>{await api('pair',{code:el('pin').value,remember:el('remember').checked});el('pin').value='';note('配对成功');await show('device');});};
for(const p of Object.keys(providers))el('provider').append(new Option(p,p));
el('provider').onchange=()=>{const p=el('provider').value;el('profile').value=p;[el('base').value,el('modelId').value]=providers[p];};el('provider').onchange();
el('config').onsubmit=e=>{e.preventDefault();run(async()=>{await api('config',{name:el('profile').value,base:el('base').value,key:el('key').value,model:el('modelId').value,stream:el('stream').checked,type:el('provider').value==='Anthropic'?'anthropic':'compatible'});el('key').value='';note('配置已保存');});};
el('testModel').onclick=()=>run(async()=>{const t=await api('task',{profile:el('profile').value,prompt:'这是连通性测试。请仅回复“连接成功”。'});await show('assistant');note('测试任务已提交 · '+t.id.slice(0,8));});
el('ask').onsubmit=e=>{e.preventDefault();run(async()=>{await api('task',{profile:el('active').value,prompt:el('prompt').value,context:conversation,visual:el('visual').checked,fallback:el('backup').value});el('prompt').value='';conversation=[];await tasks();});};
el('halt').onclick=()=>run(async()=>{await api('stop');await tasks();note('已停止本机 AI 任务');});
el('upload').onchange=()=>run(async()=>{const f=el('upload').files[0];if(!f)return;if(f.size>2097152)throw Error('单个文件上限为 2 MiB');const data=await new Promise((res,rej)=>{const r=new FileReader();r.onload=()=>res(r.result.split(',')[1]);r.onerror=()=>rej(Error('读取失败'));r.readAsDataURL(f);});await api('upload',{name:f.name,data});el('upload').value='';await files();note('文件已上传');});
async function schedules(){clean(el('schedules'));for(const s of await api('schedules'))row(el('schedules'),s.prompt+' · '+(s.kind==='start'?'服务就绪':'每 '+s.minutes+' 分钟'),button('移除',async()=>{await api('schedules/edit',{remove:s.id});await schedules();}));}
el('schedule').onsubmit=e=>{e.preventDefault();run(async()=>{await api('schedules/edit',{prompt:el('scheduledPrompt').value,profile:el('scheduledProfile').value,kind:el('kind').value,minutes:Number(el('minutes').value)});await schedules();});};
el('remote').onsubmit=e=>{e.preventDefault();run(async()=>{await api('remote/save',{url:el('remoteUrl').value,bearer:el('remoteKey').value});el('remoteKey').value='';note('远端 MCP 配置已保存');});};
el('discover').onclick=()=>run(async()=>{const list=await api('remote/list');clean(el('discovered'));for(const t of list){const box=node('article','');box.append(node('strong',t.name),node('p',t.description||''),node('pre',JSON.stringify(t.inputSchema,null,2)));const args=node('textarea','{}');args.setAttribute('aria-label','工具参数 JSON');box.append(args,button('调用',async()=>{const input=JSON.parse(args.value);if(confirm('将这些参数发送给 '+t.name+'？')){const r=await api('remote/call',{name:t.name,arguments:input,confirm:true});el('remoteResult').textContent=JSON.stringify(r,null,2);}}));el('discovered').append(box);}note('发现 '+list.length+' 个工具');});
let preview=false,frameTimer=0,point=null;
async function nextFrame(){if(!preview||tab!=='screen'||!online)return;try{const r=await api('frame');if(!preview||tab!=='screen')return;el('frame').src='data:image/jpeg;base64,'+r.jpeg;el('frame').hidden=false;}catch(e){note(e.message);}if(preview&&tab==='screen')frameTimer=setTimeout(nextFrame,1000);}
function stopPreview(){preview=false;clearTimeout(frameTimer);el('frame').hidden=true;el('frame').removeAttribute('src');el('preview').textContent='开启预览';}
el('saveFrame').onclick=()=>run(async()=>{
 const frame=await api('frame');
 const link=document.createElement('a');
 link.href='data:image/jpeg;base64,'+frame.jpeg;
 link.download='BoxAgent-'+Date.now()+'.jpg';
 document.body.append(link);
 link.click();
 link.remove();
});
el('preview').onclick=()=>{if(preview){stopPreview();return;}preview=true;el('preview').textContent='停止预览';nextFrame();};
async function control(b){const r=await api('control',b);if(r.accepted===false)throw Error('系统未执行此操作');return r;}
for(const [action,label] of [['back','返回'],['home','主页'],['recent','最近应用']])el('keys').append(button(label,()=>control({action})));
function pos(e){const r=el('frame').getBoundingClientRect();return {x:Math.min(1,Math.max(0,(e.clientX-r.left)/r.width)),y:Math.min(1,Math.max(0,(e.clientY-r.top)/r.height))};}
el('frame').onpointerdown=e=>{point=pos(e);el('frame').setPointerCapture(e.pointerId);};
el('frame').onpointercancel=()=>{point=null;};
el('frame').onpointerup=e=>{if(!point)return;const end=pos(e),start=point;point=null;run(()=>control({action:Math.hypot(start.x-end.x,start.y-end.y)<.025?'tap':'swipe',...start,endX:end.x,endY:end.y}));};
el('typeText').onclick=()=>run(()=>control({action:'text',text:el('sendText').value}));el('elements').onclick=()=>run(async()=>{el('tree').textContent=JSON.stringify((await control({action:'elements'})).elements,null,2);});
async function tv(){const r=await api('tv');clean(el('tv'));row(el('tv'),'CEC 系统声明 · '+(r.hdmiCecFeature?'支持':'未声明')+' ／ 第三方权限 · '+(r.hdmiCecPermission?'已授予':'未授予'));const level=async delta=>{await api('volume',{level:Math.min(r.localMediaMax,Math.max(0,r.localMediaVolume+delta))});await tv();};row(el('tv'),'盒子媒体音量 '+r.localMediaVolume+' / '+r.localMediaMax,...(r.fixedVolume?[]:[button('减',()=>level(-1)),button('加',()=>level(1))]));}
el('scan').onclick=()=>run(async()=>{const a=await api('renderers');clean(el('renderers'));for(const d of a)row(el('renderers'),d.address+' · '+(d.server||d.st||'媒体设备'));note('发现 '+a.length+' 个媒体渲染设备');});
el('hardware').onsubmit=e=>{e.preventDefault();run(async()=>{await api('hardware/save',{kind:el('hwKind').value,url:el('hwUrl').value,user:el('hwUser').value,secret:el('hwKey').value});el('hwKey').value='';note('连接已保存');});};
function hwButtons(){const kind=el('hwKind').value;clean(el('hwActions'));for(const [action,label] of (kind==='ha'?[['read','读取实体'],['turn_on','开启'],['turn_off','关闭']]:[['read','接收一条消息'],['publish','发布消息']]))el('hwActions').append(button(label,async()=>{const id=el('entity').value;if(action!=='read'&&!confirm(label+' · '+id+'？'))return;el('hwResult').textContent=JSON.stringify(await api(kind,{action,entity:id,topic:id,payload:el('payload').value,confirm:action!=='read'}),null,2);}));}
el('hwKind').onchange=hwButtons;hwButtons();
el('token').onclick=()=>run(async()=>{el('tokenOut').textContent=(await api('mcp-token')).token;});
el('theme').onclick=()=>{const root=document.documentElement;root.style.colorScheme=(root.style.colorScheme||((matchMedia('(prefers-color-scheme: dark)').matches)?'dark':'light'))==='dark'?'light':'dark';};
(async()=>{try{await show('device');}catch(e){if(online)note(e.message);}})();
setInterval(()=>{if(online&&!document.hidden&&!pending){pending=true;run(async()=>{if(tab==='device')await status();if(tab==='assistant')await tasks();if(tab==='settings')await logs();}).finally(()=>{pending=false;});}},4000);

async function systemReport(){
 const report=await api('system');
 const list=el('systemReport');
 clean(list);
 for(const [label,value] of Object.entries(report)){
  const description=typeof value==='boolean' ? (value?'是':'否') : String(value);
  row(list,label+' · '+description);
 }
}
el('systemButtons').append(button('刷新权限',systemReport));
for(const [type,title] of [['developer','开发者选项'],['general','系统设置首页'],['special','特殊访问列表'],['write','修改系统设置'],['install','安装来源'],['usage','使用情况访问']]){
 el('systemButtons').append(button(title,async()=>{
  await api('system/settings',{type});
  note('已请求打开电视授权页，请用遥控器确认后刷新权限');
 }));
}
for(const restore of [false,true]){
 const title=restore?'恢复上次备份':'测试写入并恢复';
 el('systemTest').append(button(title,async()=>{
  if(!confirm(title+'系统休眠超时？'))return;
  el('systemResult').textContent='';
  try{
   const result=await api('system/test',{confirm:true,restore});
   el('systemResult').textContent=result.message;
  }finally{await systemReport();}
 }));
}
