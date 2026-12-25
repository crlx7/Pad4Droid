let originalKeys;const models=['Auto','PlayStation 1','PlayStation 2','PlayStation 3','PlayStation 4','PlayStation 5','PlayStation 5 Edge','Xbox Classic','Xbox 360','Xbox One','Xbox One S','Xbox One X','Xbox Series S','Xbox Series X','Xbox Series X|S','Nintendo Switch Pro','Nintendo Switch 2 Pro','Nintendo Switch Joy-Con','Nintendo Switch 2 Joy-Con','Nintendo GameCube','Nintendo Wii Remote','Nintendo Wii Classic','Generic'];
let currentModel='',deviceToken='',delays=[],appNames={},baseSent=false,learned={},lastScan='';
function detect(d){
 if(!d)return 'Generic';
 const k=d.vendor.toString(16)+'-'+d.product.toString(16),n=d.name.toLowerCase();
 const ids={'54c-268':3,'54c-5c4':4,'54c-9cc':4,'54c-ce6':5,'54c-df2':6,'45e-28e':8,'45e-2d1':9,'45e-2dd':9,'45e-2ea':10,'45e-2fd':10,'45e-b12':14,'45e-b13':14,'57e-2009':15,'57e-2006':17,'57e-2007':17,'57e-337':19,'57e-306':20};
 if(ids[k])return models[ids[k]];
 for(const [r,i] of [[/dualsense edge/,6],[/dualsense|ps5/,5],[/dualshock ?4|ps4/,4],[/ps3|playstation\(r\)3/,3],[/ps2/,2],[/ps1/,1],[/xbox.*360/,8],[/xbox.*series/,14],[/xbox.*one s/,10],[/xbox.*one/,9],[/xbox.*classic/,7],[/gamecube/,19],[/wii.*classic/,21],[/wii remote|rvl-cnt/,20],[/joy.con.*2/,18],[/joy.con/,17],[/switch 2.*pro/,16],[/switch.*pro|pro controller/,15]])if(r.test(n))return models[i];
 return 'Generic'
}
function controllerBrand(d){if(!d)return '';const name=d.name.toLowerCase(),vid=d.vendor;
 if(/8bitdo|8bitdo/.test(name)||vid===0x2dc8)return '8BitDo';
 if(/flydigi|飞智|vader|apex/.test(name))return 'Flydigi';
 if(/gamesir|game sir|盖世小鸡/.test(name))return 'GameSir';
 if(/gulikit|guli kit/.test(name))return 'GuliKit';
 if(/razer/.test(name)||vid===0x1532)return 'Razer';
 if(/hori/.test(name)||vid===0x0f0d)return 'HORI';
 if(/powera/.test(name))return 'PowerA';
 return '';
}
function localKey(){return 'studio.'+(selected?.descriptor||selected?.name||'offline')}
function optionData(){try{return JSON.parse(localStorage.getItem(localKey()))||{}}catch(e){return {}}}
function storeOption(v){localStorage.setItem(localKey(),JSON.stringify({...optionData(),...v}))}
function recordEvent(e){
 if(Number.isFinite(e.delay)){delays.push(e.delay);if(delays.length>100)delays.shift();$('delay').textContent=e.delay+' ms'}
 lastScan=' · KEY '+e.code+' / SCAN '+(e.scan??'—');
 if(learned.wait&&tab==='settings'){storeOption({share:e.code});learned.wait=false;deviceToken='';studioDevice();renderMapping()}
 showStats()
}
function showStats(){
 const sorted=[...delays].sort((a,b)=>a-b);
 $('stats').textContent=(sorted.length?'P50 '+sorted[Math.floor(sorted.length*.5)]+' ms · P95 '+sorted[Math.ceil(sorted.length*.95)-1]+' ms · n='+sorted.length:'')+lastScan
}
function clearTiming(){delays=[];lastScan='';$('delay').textContent='—';showStats()}
function studioDevice(){
 let token=localKey()+':'+selected?.id;
 if(token===deviceToken)return;
 originalKeys??={...keyNames};for(const k of Object.keys(keyNames))delete keyNames[k];Object.assign(keyNames,originalKeys); deviceToken=token;clearTiming();learned.wait=false;baseSent=!!selected?.lightStatus?.saved;
 const cfg=optionData();if(selected&&rgbCapable())syncAppRules();currentModel=cfg.model&&cfg.model!=='Auto'?cfg.model:detect(selected);
 $('model').value=cfg.model||'Auto';$('alias').value=cfg.alias||'';
 for(const id of ['alias','model','rename','learnShare'])$(id).disabled=!selected;
 const m=models.indexOf(currentModel),ps=m>=1&&m<=6,nin=m>=15&&m<=21,xb=m>=7&&m<=14,series=m>=12&&m<=14;
 const face=ps?['×','○','□','△']:nin?['B','A','Y','X']:['A','B','X','Y'];
 const shoulder=ps?['L1','R1','L2','R2']:nin?['L','R','ZL','ZR']:xb?['LB','RB','LT','RT']:['L1','R1','L2','R2'];
 if(m===19)shoulder.splice(0,4,'L','Z','L','R');
 if(m===7)shoulder.splice(0,4,'White','Black','LT','RT');
 const aux=ps?(m<=3?['Select','Start','PS']:[m===4?'Share':'Create','Options','PS']):xb?(m<=8?['Back','Start','Xbox']:['View','Menu','Xbox']):nin?['−','+','Home']:['Select','Start','Mode'];
 if(m===19)aux.splice(0,3,'','Start','');
 if(m===20)face.splice(0,4,'A','B','1','2');
 for(const [i,c] of [96,97,99,100].entries())keyNames[c]=face[i];
 shoulder.forEach((v,i)=>keyNames[102+i]=v);
 [109,108,110].forEach((v,i)=>keyNames[v]=aux[i]||'KEY '+v);
 keyNames[106]=ps?'L3':'LS';keyNames[107]=ps?'R3':'RS';
 if(cfg.share!=null&&!commonKeys.includes(cfg.share))extraNames[cfg.share]=nin?'Capture':'Share';if(cfg.share!=null)keyNames[cfg.share]=nin?'Capture':'Share';
 $('modelName').textContent=currentModel;
 $('identityInfo').textContent=selected?selected.name+' · '+(cfg.model&&cfg.model!=='Auto'?'Manual':'Auto')+' · '+detect(selected)+(controllerBrand(selected)?' · '+controllerBrand(selected):''):'—';
 $('learnShare').textContent=nin?'Identificar Capture':'Identificar Share';
 $('learnShare').hidden=!(series||nin);
 document.querySelectorAll('.trigger>span').forEach((el,i)=>el.textContent=shoulder[i+2]);
 document.querySelectorAll('#touchPrimary option,#touchSecondary option').forEach(o=>{if(+o.value)o.textContent=keyNames[o.value]});
 document.querySelectorAll('#axisMap .setting>span').forEach((el,i)=>{if(i>=4)el.textContent=shoulder[i-2]});
 roleLabels.lt=shoulder[2];roleLabels.rt=shoulder[3];
 drawPad(m,ps,xb,nin,series,cfg.share);
 renderLightState()
}
function drawPad(m,ps,xb,nin,series,share){
 const modern=ps&&m>=4,asym=xb||nin&&m!==21,wii=m===20,cube=m===19,joy=m===17||m===18;
 const text=(x,y,t,size=11)=>'<text text-anchor="middle" x="'+x+'" y="'+(y+size*.34)+'" font-size="'+size+'" fill="#f2f6ff">'+t+'</text>';
 function key(c,x,y,r=13,t=keyNames[c],color='#142339'){return '<g data-code="'+c+'"><circle cx="'+x+'" cy="'+y+'" r="'+r+'" fill="'+color+'" stroke="#687d99"/>'+text(x,y,t,ps&&c>=96&&c<=100?17:10)+'</g>'}
 function stick(x,y,id,c){return '<g data-code="'+c+'"><circle cx="'+x+'" cy="'+y+'" r="25" fill="#07101e" stroke="#52617b"/><g id="'+id+'"><circle cx="'+x+'" cy="'+y+'" r="18" fill="url(#cap)" stroke="#8192a8"/><circle cx="'+x+'" cy="'+y+'" r="13" fill="none" stroke="#101827"/></g></g>'}
 function cross(x,y){return [19,22,20,21].map((c,i)=>'<g data-code="'+c+'" transform="translate('+x+' '+y+') rotate('+i*90+')"><path d="M-9 -28H9V-8L0 0 -9 -8Z" fill="#091321" stroke="#556a85"/><path d="M-4 -17L0 -22 4 -17" fill="none" stroke="#bacde8"/></g>').join('')}
 const body=ps?'M82 39Q45 39 32 91L11 190Q7 231 43 232Q60 232 99 175L134 182H286L321 175Q360 232 377 232Q413 231 409 190L388 91Q375 39 338 39Z':'M94 39Q49 34 27 111L10 183Q4 226 38 231Q58 236 107 185Q210 168 313 185Q362 236 382 231Q416 226 410 183L393 111Q371 34 326 39Q210 53 94 39Z';
 let a='<svg viewBox="0 0 420 245" style="width:100%;display:block"><defs><linearGradient id="shell" x2=".35" y2="1"><stop stop-color="'+(m>=5&&m<=6?'#ebf2ff':cube?'#6562b9':'#485b75')+'"/><stop offset="1" stop-color="'+(m>=5&&m<=6?'#8a9eb8':cube?'#322e65':'#111d30')+'"/></linearGradient><linearGradient id="cap" x2="0" y2="1"><stop stop-color="#465975"/><stop offset="1" stop-color="#172434"/></linearGradient></defs>';
 if(wii){a+='<rect x="166" y="6" width="88" height="232" rx="17" fill="url(#shell)"/>'+cross(210,52)+key(96,210,104,17)+key(109,184,141,10)+key(110,210,141,12)+key(108,236,141,10)+key(99,210,178)+key(100,210,211)+key(97,278,104); }
 else{
 for(let i=0;i<2;i++)for(let j=0;j<2;j++){
 let c=102+i+2*j,x=i?334:86,y=j?12:32;
 a+='<g data-code="'+c+'"><rect x="'+(x-29)+'" y="'+(y-9)+'" width="58" height="19" rx="7" fill="#16243a" stroke="#657996"/>'+text(x,y,keyNames[c],10)+'</g>'}
 a+=joy?'<rect x="35" y="41" width="350" height="163" rx="35" fill="#12243b"/><rect x="35" y="41" width="104" height="163" rx="35" fill="#1973ce"/><rect x="281" y="41" width="104" height="163" rx="35" fill="#ae384d"/>':'<path d="'+body+'" fill="url(#shell)" stroke="#758aa7"/>';
 if(modern)a+='<rect x="153" y="47" width="114" height="57" rx="9" fill="#111e31" stroke="#6e829c"/>'+text(210,79,'TOUCHPAD',8);
 a+=cross(asym?139:88,asym?149:94);
 if(joy)a=a.replace('translate(139 149)','translate(87 160)').replaceAll('translate(139 149)','translate(87 160)');
 if(cube)a+=key(96,330,98,19,'A','#13805c')+key(97,300,119,11,'B','#ac3946')+key(99,363,93)+key(100,326,65);
 else [[332,122],[360,94],[304,94],[332,66]].forEach(([x,y],i)=>a+=key([96,97,99,100][i],x,y,13,keyNames[[96,97,99,100][i]],xb?['#156645','#9c3046','#1857b1','#866008'][i]:'#111c2d'));
 if(!cube)a+=key(109,modern?134:175,modern?69:99,15,modern?keyNames[109].slice(0,3):keyNames[109]);
 a+=key(108,cube?210:modern?286:245,cube?111:modern?69:99,15,modern?"Opt":keyNames[108]);
 if(!cube&&m!==1&&m!==2)a+=key(110,210,modern?135:68,16);
 if(series||nin&&!cube)a+=key(share??-2,210,120,11,'⇧');
 a+=stick(asym?88:145,asym?93:151,'miniL',106)+stick(joy?332:275,joy?169:154,'miniR',107);
 }
 $('art').innerHTML=a+'</svg><i id="previewLight"></i>'+(wii?'<i hidden id="miniL"></i><i hidden id="miniR"></i>':'');
}
function studioInfo(){
 let info={};try{info=JSON.parse(Native.info(selected?.id??-1))}catch(e){}
 const level=selected&&Number.isInteger(info.battery)&&info.battery>=0&&info.battery<=100?info.battery:null;
 $('battery').textContent=level===null?'—':level+'%';
 $('batteryFill').style.width=(level??0)+'%';$('batteryFill').classList.toggle('low',level!==null&&level<=20);
 const source={android:'Nível informado pelo Android.',related:'Nível informado por outra interface do mesmo controle.',bluetooth:'Último nível informado pelo Bluetooth do Android.',ble:'Última leitura do serviço de bateria Bluetooth LE.'};
 const reason={disconnected:'Conecte o controle para consultar a bateria.',ambiguous:'Há controles com identificação semelhante; não foi possível associar a bateria com segurança.',permission:'Permita dispositivos próximos para consultar o Bluetooth.',unavailable:'O controle ou o Android não informou a porcentagem. Reconecte o controle e tente novamente.'};
 const status={2:'Carregando',3:'Descarregando',4:'Conectado, sem carregar',5:'Carga completa'};
 $('batteryStatus').textContent=level===null?'Sem leitura':(status[info.batteryStatus]||'Nível informado');
 $('batterySource').textContent=level===null?(reason[selected?(info.batteryReason||'unavailable'):'disconnected']):source[info.batterySource]||'Nível informado pelo Android.';
 $('batteryRefresh').disabled=!selected;
 $('batteryPermission').hidden=!(selected&&info.batteryReason==='permission');
 $('batteryBle').hidden=!(selected&&info.batteryBle&&level===null);
 $('batteryBle').disabled=info.batteryQuery==='reading';
 const queries={reading:'Consultando serviço de bateria BLE…',unsupported:'O controle não oferece o serviço padrão de bateria BLE.',failed:'A leitura BLE não foi concluída. Reconecte o controle e tente novamente.',success:'Leitura BLE concluída.'};
 $('batteryQuery').hidden=!(selected&&queries[info.batteryQuery]);$('batteryQuery').textContent=queries[info.batteryQuery]||'';
 $('heat').textContent=info.phoneTemp==null?'—':info.phoneTemp.toFixed(1)+' °C';
 $('transport').textContent=!selected?'—':info.usb?'USB · VID/PID':info.bt?'Bluetooth ?':'HID';
 if(selected&&optionData().alias)$('deviceName').textContent=optionData().alias;
 $('ready').textContent=[(info.access||info.windowAccess)?'✓ Acesso':'○ Acesso',background.running?'✓ Monitor':'○ Monitor',rgbCapable()&&(baseSent||lightStatus?.saved)?'✓ RGB':'○ RGB'].join('   /   ');
 $('addRule').disabled=!(rgbCapable()&&$('packages').value);$('testRule').disabled=!(rgbCapable()&&optionData().rules?.[$('packages').value]);
 $('alternativeDetection').hidden=info.windowAvailable===false;
 $('permissionState').textContent=(info.batteryExempt?'✓ Bateria':'○ Bateria')+' · '+(info.notifications?'✓ Notificações':'○ Notificações')+' · '+((info.access||info.windowAccess)?'✓ Apps':'○ Apps');
}
const appIcons=new Map();
let appIconObserver=null;
function appIcon(pkg,label,eager=false){
 const img=document.createElement('img');img.className='app-icon';img.alt='';img.loading='lazy';
 const shell=document.createElement('span');shell.className='app-icon-shell';shell.textContent=(label||pkg).slice(0,1).toUpperCase();shell.append(img);
 function load(){if(!appIcons.has(pkg)){let data='';try{data=Native.appIcon(pkg)}catch(e){}appIcons.set(pkg,data)}
 const data=appIcons.get(pkg);if(typeof data==='string'&&data.startsWith('data:image/png;base64,'))img.src=data;}
 if(!eager&&typeof IntersectionObserver==='function'){if(!appIconObserver)appIconObserver=new IntersectionObserver(entries=>entries.forEach(e=>{if(e.isIntersecting){e.target._load();appIconObserver.unobserve(e.target)}}));shell._load=load;appIconObserver.observe(shell);}else load();
 return shell;
}
function appSelection(){
 const pkg=$('packages').value,label=appNames[pkg]||pkg,box=$('selectedApp');box.replaceChildren();
 if(pkg){box.append(appIcon(pkg,label,true),document.createTextNode(label));const rule=optionData().rules?.[pkg];if(rule)$('ruleHex').value=rule;}
 for(const card of document.querySelectorAll('.app-tile'))card.classList.toggle('chosen',card.dataset.pkg===pkg);
 studioInfo();
}
function renderAppCards(){
 if(appIconObserver)appIconObserver.disconnect();
 const grid=$('appCards');grid.replaceChildren();
 const q=$('appSearch').value.trim().toLocaleLowerCase();
 const entries=Object.entries(appNames).sort((a,b)=>a[1].localeCompare(b[1])).filter(([pkg,label])=>(label+' '+pkg).toLocaleLowerCase().includes(q));
 $('appCount').textContent=entries.length+' / '+Object.keys(appNames).length;
 for(const [pkg,label] of entries){
 const b=document.createElement('button');b.className='app-tile';b.dataset.pkg=pkg;
 const text=document.createElement('span');text.textContent=label;const mark=document.createElement('i');mark.className='app-rule-dot';const c=optionData().rules?.[pkg];if(c)mark.style.background=c;else mark.hidden=true;
 b.append(appIcon(pkg,label),text,mark);b.onclick=()=>{$('packages').value=pkg;appSelection()};grid.append(b);
 }
 appSelection();
}
function loadApps(){
 const previous=$('packages').value;
 try{appNames=JSON.parse(Native.appList())}catch(e){}
 $('packages').replaceChildren(...Object.entries(appNames).sort((a,b)=>a[1].localeCompare(b[1])).map(([pkg,name])=>new Option(name+' · '+pkg,pkg)));
 if(appNames[previous])$('packages').value=previous;
 const list=$('rulesList');list.replaceChildren();
 for(const [pkg,color] of Object.entries(optionData().rules||{})){
 const row=document.createElement('div');row.className='rule';const edit=document.createElement('button');const label=appNames[pkg]||pkg;edit.append(appIcon(pkg,label,true),document.createTextNode(label+' · '+color));edit.style.borderLeft='6px solid '+color;edit.onclick=()=>{$('packages').value=pkg;$('ruleHex').value=color;appSelection()};
 const del=document.createElement('button');del.textContent='×';del.onclick=()=>changeRule(pkg,null);row.append(edit,del);list.append(row)}
 renderAppCards();
}
function syncAppRules(){
 if(!selected||typeof Native?.rules!=='function')return;
 const saved=optionData().rules;if(!saved)return;
 const rules={};
 for(const [pkg,hex] of Object.entries(saved))if(hexValid(hex)){
 let c=correctedColor(hex);if(profile.brightnessMode==='rgb')c=rgbHex(rgbValues(c).map(v=>v*profile.brightness/100));rules[pkg]=c;
 }
 call('rules',selected.id,JSON.stringify(rules));
}
function changeRule(pkg,color){
 if(!selected||!pkg)return;
 if(color){if(!profile.restoreLight){profile.restoreLight=true;save();call('setRestore',selected.id,true)}if(!baseSent&&!lightStatus?.saved){save();applyLight();}}
 const rules=optionData().rules||{};if(color)rules[pkg]=color;else delete rules[pkg];
 storeOption({rules});syncAppRules();loadApps();if(color&&!background.running)call('setBackground',true);else if(color){let i={};try{i=JSON.parse(Native.info(selected.id))}catch(e){} if(!i.access&&!i.windowAccess)call('usage');}
}
function startStudio(){
 $('model').replaceChildren(...models.map(m=>new Option(m,m)));
 $('batteryRefresh').onclick=()=>studioInfo();
 $('batteryPermission').onclick=()=>call('batteryPermission');
 $('batteryBle').onclick=()=>{if(selected){call('queryBattery',selected.id);$('batteryBle').disabled=true;setTimeout(studioInfo,350);}};

 $('model').onchange=()=>{storeOption({model:$('model').value});deviceToken='';updateDevices({devices})};
 $('rename').onclick=()=>{storeOption({alias:$('alias').value.trim()});updateDevices({devices})};
 $('btName').onclick=openBluetooth;$('clearStats').onclick=clearTiming;
 $('packages').onchange=appSelection;$('appSearch').oninput=renderAppCards;$('windowAccess').onclick=()=>call('windowAccess'); $('grant').onclick=()=>call('usage');$('goMonitor').onclick=()=>document.querySelector('[data-target=hardware]').click();
 $('testRule').onclick=()=>{if(selected)call('testRule',selected.id,$('packages').value)};
 $('addRule').onclick=()=>changeRule($('packages').value,$('ruleHex').value);
 $('learnShare').onclick=()=>{learned.wait=true;$('learnShare').textContent='Pressione Share / Capture…'};
 setInterval(()=>{if(!document.hidden)studioInfo()},2000);
}
