'use strict';
const $=id=>document.getElementById(id);
const Native=window.PadNative;
const clamp=(v,a,b)=>Math.min(b,Math.max(a,v));
const roles=['lx','ly','rx','ry','lt','rt'];
const roleLabels={lx:'Esquerdo · X',ly:'Esquerdo · Y',rx:'Direito · X',ry:'Direito · Y',lt:'Gatilho L2',rt:'Gatilho R2'};
const keyNames={19:'Direcional ↑',20:'Direcional ↓',21:'Direcional ←',22:'Direcional →',96:'× / A',97:'○ / B',98:'Botão C',99:'□ / X',100:'△ / Y',101:'Botão Z',102:'L1',103:'R1',104:'L2',105:'R2',106:'L3',107:'R3',108:'Options / Start',109:'Share / Select',110:'PS / Mode'};
const commonKeys=[96,97,99,100,102,103,104,105,106,107,19,20,21,22,108,109,110];
let devices=[], selected=null, profile=null, raw={}, physical=new Set(), extraNames={}, lastCode=null, calibration=null, listening=false, toastTimer, drawPending=false, tab='panel';
let pendingColorSelection=false;
let lightTarget=-1, rgbTimer=null, audioOutputs=[], audioSelected=null, lastLightCommand='';
let lightStatus=null, background={running:false,requested:false}, touchNodes=[],touchDetected=false,touchNode=-1,touchModeSignature='',touchKeyListening=false,touchSeen=false;
let touchCursor={x:.5,y:.5,clicks:0,last:'—',buttons:0,start:null},touchVirtual=new Set(),touchFlashTimer;
const clickActions=['left','right','middle','96','97','99','100','none'];
const hexValid=s=>typeof s==='string'&&/^#[0-9a-fA-F]{6}$/.test(s);
const numeric=(val,def,min,max)=>typeof val==='number'&&Number.isFinite(val)?clamp(val,min,max):def;
function padKey(d){return 'padstudio.profile.v1.'+(d.descriptor||d.name+'-'+d.vendor+'-'+d.product)}
function axisInfo(id){return selected?.axes.find(a=>String(a.axis)===String(id))}
function defaults(d){
 const has=n=>d?.axes?.some(a=>a.axis===n);
 const choose=(...arr)=>arr.find(has)??null;
 const right=has(11)&&has(14)?[11,14]:[choose(12,11),choose(13,14)];
 return {version:1, axes:{lx:choose(0),ly:choose(1),rx:right[0],ry:right[1],lt:choose(17,23,20),rt:choose(18,22,21)},cal:{},deadzone:10,sensitivity:100,invert:{lx:false,ly:false,rx:false,ry:false},map:{},color:'#00FF00',brightness:100,brightnessMode:'alpha',lightModel:d?.vendor===0x54c?'sony':'raw',order:'RGB',gains:{R:100,G:100,B:100},autoRgb:true,clearRgb:false,restoreLight:true,touch:{enabled:true,speed:100,invertX:false,invertY:false,tap:true,primary:'left',secondary:'right',key:null,source:null},vibration:true,strength:60};
}
function sanitize(p,d){
 let out=defaults(d); if(!p||p.version!==1)return out;
 for(const role of roles){
  const a=p.axes?.[role];
  if(a===null||d?.axes.some(x=>x.axis===a))out.axes[role]=a;
 }
 for(const role of roles.slice(0,4)){
  const c=p.cal?.[role];
  if(c&&[c.min,c.center,c.max].every(Number.isFinite)&&c.min<c.center&&c.center<c.max)out.cal[role]={min:c.min,center:c.center,max:c.max};
  out.invert[role]=p.invert?.[role]===true;
 }
 out.deadzone=numeric(p.deadzone,10,0,40);out.sensitivity=numeric(p.sensitivity,100,50,200);
 out.strength=numeric(p.strength,60,1,100);out.vibration=p.vibration!==false;
 if(hexValid(p.color))out.color=p.color.toUpperCase();
 out.brightness=numeric(p.brightness,100,0,100);out.brightnessMode=p.brightnessMode==='rgb'?'rgb':'alpha';
 if(['raw','sony','warm'].includes(p.lightModel))out.lightModel=p.lightModel;
 if(['RGB','RBG','GRB','GBR','BRG','BGR'].includes(p.order))out.order=p.order;
 for(const c of ['R','G','B'])out.gains[c]=numeric(p.gains?.[c],100,0,100);
 out.autoRgb=p.autoRgb!==false;out.clearRgb=false;out.restoreLight=p.restoreLight!==false;
 out.touch.enabled=p.touch?.enabled!==false;out.touch.speed=numeric(p.touch?.speed,100,25,300);out.touch.invertX=p.touch?.invertX===true;out.touch.invertY=p.touch?.invertY===true;out.touch.tap=p.touch?.tap!==false;
 if(clickActions.includes(p.touch?.primary))out.touch.primary=p.touch.primary;
 if(clickActions.includes(p.touch?.secondary))out.touch.secondary=p.touch.secondary;
 if(Number.isInteger(p.touch?.key)&&p.touch.key>=0&&p.touch.key<1000)out.touch.key=p.touch.key;
 if(p.touch?.source&&typeof p.touch.source.name==='string')out.touch.source={name:p.touch.source.name,vendor:p.touch.source.vendor,product:p.touch.source.product};
 for(const [k,v] of Object.entries(p.map||{}))if(/^\d+$/.test(k)&&Number(k)<1000&&Number.isInteger(v)&&v>=-1&&v<1000)out.map[k]=v;
 return out;
}
function loadProfile(d){try{return sanitize(JSON.parse(localStorage.getItem(padKey(d))),d)}catch(e){return defaults(d)}}
function storedProfile(d){try{const old=JSON.parse(localStorage.getItem(padKey(d)));return !!old&&hexValid(old.color)&&!Object.prototype.hasOwnProperty.call(old,'restoreLight')}catch(e){return false}}
function save(){
 if(!selected||!profile)return;
 try{localStorage.setItem(padKey(selected),JSON.stringify(profile));$('saveBadge').textContent='SALVO';}catch(e){$('saveBadge').textContent='NÃO SALVO';toast('Não foi possível salvar no armazenamento local.',true)}
}
function toast(message,error=false){
 $('toast').hidden=false;$('toast').textContent=message;$('toast').classList.toggle('error',error);clearTimeout(toastTimer);toastTimer=setTimeout(()=>$('toast').hidden=true,3500);
}
function call(method,...args){if(Native&&typeof Native[method]==='function'){try{Native[method](...args);return true}catch(e){toast('Falha ao acessar o Android.',true)}}else toast('Recurso disponível no aplicativo Android.',true);return false}
function displayName(code){return keyNames[code]||extraNames[code]||'Botão '+code}
function setDevice(d){
 if(selected&&selected?.id===d?.id&&selected?.descriptor===d?.descriptor&&profile){
  selected=d;
  if(d?.lightStatus)lightStatus=d.lightStatus;
  if(d?.touchpad)updateTouchDevices(d.touchpad);
  return;
 }
 clearTimeout(rgbTimer);pendingColorSelection=false;lightTarget=-1;lastLightCommand='';touchNode=-1;touchModeSignature='';touchKeyListening=false;touchSeen=false;
 touchVirtual.clear();resetTouchCursor(false);
 selected=d||null;raw={};physical.clear();extraNames={};lastCode=null;calibration=null;listening=false;profile=selected?loadProfile(selected):defaults(null);
 lightStatus=selected?.lightStatus||null;
 if(lightStatus?.targetName)lightTarget=(selected?.lights||[]).find(l=>l.name===lightStatus.targetName)?.id??-1;
 if(lightStatus?.saved&&typeof lightStatus.restore==='boolean')profile.restoreLight=lightStatus.restore;
 $('rgbDiagnostic').textContent='Nenhuma leitura de luz.';
 if(Native)call('select',selected?.id??-1);
 updateTouchDevices(selected?.touchpad||{nodes:[],detected:false,padId:selected?.id??-1});
 if(selected&&Native&&typeof Native.syncLight==='function'&&rgbCapable()){
  const c=lightCommand();
  call('syncLight',selected.id,c.color,c.brightness,-1,profile.restoreLight,storedProfile(selected));
 }
 renderSettings();renderMapping();renderTouch();
}
function updateDevices(snapshot){
 devices=Array.isArray(snapshot?.devices)?snapshot.devices:[];
 const d=devices.find(x=>x.id===selected?.id)||devices[0]||null;
 setDevice(d);studioDevice();
 const s=$('devices');s.replaceChildren();
 devices.forEach(x=>{let o=document.createElement('option');o.value=x.id;o.textContent=x.name;s.append(o)});
 s.hidden=devices.length<2;$('connect').hidden=devices.length>1;
 if(d)s.value=d.id;
 $('statusLight').classList.toggle('off',!d);$('statusLight').innerHTML='<i></i> '+(d?'Conectado':'Desconectado');
 $('deviceName').textContent=d?d.name:'Conecte seu controle';
 $('deviceMeta').textContent=d?'VID '+d.vendor.toString(16).toUpperCase().padStart(4,'0')+' · PID '+d.product.toString(16).toUpperCase().padStart(4,'0')+' · '+d.axes.length+' eixos disponíveis':'Pareie o controle nas configurações de Bluetooth.';
 $('connect').innerHTML=d?'Configurações Bluetooth <span>→</span>':'Conectar controle <span>→</span>';
 studioInfo();updateHardware();renderSettings();renderMapping();renderAudio();renderTouch();if(tab==="apps")loadApps();scheduleDraw();
}
function renderSettings(){
 if(!profile)profile=defaults(null);
 $('deadzone').value=profile.deadzone;$('deadValue').textContent=profile.deadzone+'%';
 $('sensitivity').value=profile.sensitivity;$('sensValue').textContent=(profile.sensitivity/100).toFixed(2)+'×';
 $('inverts').replaceChildren();
 roles.slice(0,4).forEach(role=>{
  let label=document.createElement('label');label.className='invert';
  let box=document.createElement('input');box.type='checkbox';box.checked=profile.invert[role];box.disabled=!selected;
  box.onchange=()=>{profile.invert[role]=box.checked;save();scheduleDraw()};
  label.append(box,roleLabels[role]);$('inverts').append(label)
 });
 $('axisMap').replaceChildren();
 roles.forEach(role=>{
  let line=document.createElement('div');line.className='setting';let name=document.createElement('span');name.textContent=roleLabels[role];
  let sel=document.createElement('select');sel.disabled=!selected;
  let none=document.createElement('option');none.value='none';none.textContent='Nenhum';sel.append(none);
  selected?.axes.forEach(a=>{let o=document.createElement('option');o.value=a.axis;o.textContent=a.name+' ('+a.axis+')';sel.append(o)});
  sel.value=profile.axes[role]??'none';
  sel.onchange=()=>{if(calibration)cancelCalibration();profile.axes[role]=sel.value==='none'?null:Number(sel.value);delete profile.cal[role];save();scheduleDraw()};
  line.append(name,sel);$('axisMap').append(line)
 });
 $('calAction').disabled=!selected;$('deadzone').disabled=!selected;$('sensitivity').disabled=!selected;$('resetCal').disabled=!selected;
 renderCalibration();updateHardware();
}
function availableKeys(){return [...new Set([...commonKeys,...Object.keys(extraNames).map(Number),...Object.keys(profile?.map||{}).map(Number),...Object.values(profile?.map||{}).filter(x=>x>=0)])]}
function renderMapping(){
 $('mappingList').replaceChildren();const codes=availableKeys();
 for(const code of codes){
  const row=document.createElement('div');row.className='mapping-row';row.id='mapping-'+code;
  const info=document.createElement('div');info.textContent=displayName(code);const meta=document.createElement('small');meta.textContent='KEYCODE '+code;info.append(meta);
  const select=document.createElement('select');select.disabled=!selected;select.setAttribute('aria-label','Função de '+displayName(code));
  const none=document.createElement('option');none.textContent='Desativar';none.value=-1;select.append(none);
  codes.forEach(c=>{let o=document.createElement('option');o.value=c;o.textContent=displayName(c);select.append(o)});
  select.value=profile?.map?.[code]??code;
  select.onchange=()=>{let v=Number(select.value);if(v===code)delete profile.map[code];else profile.map[code]=v;save();scheduleDraw()};
  row.append(info,select);$('mappingList').append(row)
 }
 $('mappingLast').textContent=lastCode===null?'—':displayName(lastCode);$('listenBtn').disabled=!selected;$('resetMap').disabled=!selected;
}
function axisRaw(role){
 const id=profile.axes[role];const a=axisInfo(id);
 if(!a||a.max<=a.min)return 0;
 const value=raw[id];if(!Number.isFinite(value))return 0;
 if(role==='lt'||role==='rt')return clamp((value-a.min)/(a.max-a.min),0,1);
 const mid=(a.min+a.max)/2;
 return clamp(value>=mid?(value-mid)/(a.max-mid):(value-mid)/(mid-a.min),-1,1);
}
function axisCal(role){
 const id=profile.axes[role],a=axisInfo(id),value=raw[id];if(!a||!Number.isFinite(value)||a.max<=a.min)return 0;
 const c=profile.cal[role];let center=c?.center??(a.min+a.max)/2,min=c?.min??a.min,max=c?.max??a.max;
 let output=value>=center?(value-center)/Math.max(.00001,max-center):(value-center)/Math.max(.00001,center-min);
 output=clamp(output,-1,1);return profile.invert[role]?-output:output;
}
function processStick(x,y){
 let dx=axisCal(x),dy=axisCal(y),m=Math.hypot(dx,dy),dz=profile.deadzone/100;
 if(m<=dz||m===0)return [0,0];
 const output=clamp((m-dz)/(1-dz)*profile.sensitivity/100,0,1);
 return [dx/m*output,dy/m*output];
}
function trigger(role){let code=role==='lt'?104:105;return axisInfo(profile.axes[role])&&Number.isFinite(raw[profile.axes[role]])?axisRaw(role):(physical.has(code)?1:0)}
function allPressed(){
 let all=new Set(physical);const x=raw[15]||0,y=raw[16]||0;
 if(x<-.5)all.add(21);if(x>.5)all.add(22);if(y<-.5)all.add(19);if(y>.5)all.add(20);
 if(trigger('lt')>.6)all.add(104);if(trigger('rt')>.6)all.add(105);
 return all;
}
function setDot(id,x,y){let o=$(id);o.style.left=50+x*43+'%';o.style.top=50+y*43+'%'}
function draw(){
 drawPending=false;if(!profile)return;
 const [lx,ly]=processStick('lx','ly'),[rx,ry]=processStick('rx','ry');
 setDot('leftDot',lx,ly);setDot('rightDot',rx,ry);setDot('leftRaw',axisRaw('lx'),axisRaw('ly'));setDot('rightRaw',axisRaw('rx'),axisRaw('ry'));
 $('miniL').style.transform='translate('+lx*9+'px,'+ly*9+'px)';$('miniR').style.transform='translate('+rx*9+'px,'+ry*9+'px)';
 for(const [prefix,x,y] of [['left',lx,ly],['right',rx,ry]]){
  $(prefix+'Coord').textContent='X '+x.toFixed(2)+' · Y '+y.toFixed(2);
  $(prefix+'Dead').style.width=profile.deadzone+'%';$(prefix+'Dead').style.height=profile.deadzone+'%';
 }
 for(const role of ['lt','rt']){let val=Number((trigger(role)*100).toFixed(2));$(role+'Bar').style.width=val+'%';$(role+'Text').textContent=val+'%'}
 let pressed=allPressed();
 document.querySelectorAll('[data-code]').forEach(el=>el.classList.toggle('pressed',pressed.has(Number(el.dataset.code))));
 $('lastButton').textContent=lastCode===null?'Nenhum botão':displayName(lastCode);
 $('activityIndicator').textContent=selected?(pressed.size||Math.hypot(lx,ly,rx,ry)>.03?'ATIVO':'PRONTO'):'AGUARDANDO';$('activityIndicator').classList.toggle('good',!!selected);
 const outputs=new Set([...pressed].map(code=>profile.map[code]??code).filter(code=>code>=0));for(const code of touchVirtual)outputs.add(code);
 const output=$('outputButtons');output.replaceChildren();
 if(outputs.size){output.classList.remove('empty');for(const code of outputs){let chip=document.createElement('span');chip.className='chip';chip.textContent=displayName(code);output.append(chip)}}
 else{output.classList.add('empty');output.textContent='Pressione um botão para testar.'}
 const monitor=$('axisMonitor');
 if(monitor.parentElement.open){
  monitor.replaceChildren();if(!selected)monitor.textContent='Nenhum controle conectado.';
  else selected.axes.forEach(a=>{let line=document.createElement('div'),label=document.createElement('span'),v=document.createElement('span');label.textContent=a.name+' ['+a.min.toFixed(2)+', '+a.max.toFixed(2)+']';v.textContent=Number.isFinite(raw[a.axis])?raw[a.axis].toFixed(3):'—';line.append(label,v);monitor.append(line)});
 }
}
function scheduleDraw(){if(!drawPending){drawPending=true;requestAnimationFrame(draw)}}
function rgbValues(hex){return [1,3,5].map(i=>parseInt(hex.slice(i,i+2),16))}
function rgbHex(arr){return '#'+arr.map(v=>clamp(Math.round(v),0,255).toString(16).padStart(2,'0')).join('').toUpperCase()}
function colorModel(){
 const m=profile?.lightModel||'raw';
 return m==='warm'?{g:.8,b:.55,gamma:1.75}:m==='sony'?{g:.88,b:.73,gamma:1.55}:{g:1,b:1,gamma:1};
}
function correctedColor(hex=profile.color){
 const rgb=rgbValues(hex),m=colorModel();
 // Per-channel gain and a continuous response curve, rather than a single orange special case.
 const vals={R:rgb[0]*profile.gains.R/100,G:255*Math.pow(rgb[1]/255,m.gamma)*m.g*profile.gains.G/100,B:rgb[2]*m.b*profile.gains.B/100};
 return rgbHex(profile.order.split('').map(c=>vals[c]));
}
function estimatedColor(hex){
 const raw=rgbValues(hex),m=colorModel(),channels={};
 for(const [i,c] of [...profile.order].entries())channels[c]=raw[i];
 const r=channels.R/Math.max(.01,profile.gains.R/100);
 const g=255*Math.pow(clamp(channels.G/(255*m.g*Math.max(.01,profile.gains.G/100)),0,1),1/m.gamma);
 const b=channels.B/(m.b*Math.max(.01,profile.gains.B/100));
 return rgbHex([r,g,b]);
}
function rgbCapable(){return !!selected && (selected.rgb>0 || (selected.lights||[]).some(l=>l.rgb||l.channel>=0))}
function lightCommand(direct=null,off=false){
 let color=off?'#000000':direct||correctedColor();
 let brightness=off?0:Math.round(profile.brightness*255/100);
 if(!off&&profile.brightnessMode==='rgb'&&!direct){color=rgbHex(rgbValues(color).map(v=>v*profile.brightness/100));brightness=profile.brightness===0?0:255;}
 return {color,brightness};
}
function applyLight(direct=null,off=false){
 clearTimeout(rgbTimer);
 if(!rgbCapable()){toast('O Android não expõe esta luz.',true);return}
 const {color,brightness}=lightCommand(direct,off);
 const manual=pendingColorSelection;pendingColorSelection=false;
 if(!call('color',selected.id,color,brightness,lightTarget,false,profile.restoreLight,manual)){$('rgbDiagnostic').textContent='Não foi possível solicitar o comando.';return}
 if(manual&&['christmas','rainbow','ocean','sunset','police','candle'].includes($('effect').value)){
  storeOption({effect:'steady'});$('effect').value='steady';if(lightStatus)lightStatus.effect='steady';renderFadeSettings();
 }
 baseSent=true;if(typeof syncAppRules==='function')syncAppRules();lastLightCommand=color+' · brilho '+(off?0:profile.brightness)+'%';
 $('rgbDiagnostic').textContent='Comando solicitado: '+lastLightCommand+'\nAguardando leitura do driver…';
}
function updateBackground(data){
 background={requested:data?.requested===true,running:data?.running===true};
 $('backgroundEnabled').checked=background.requested||background.running;
 $('backgroundBadge').textContent=background.running?'MONITOR ATIVO':background.requested?'INICIANDO':'DESLIGADO';
 $('backgroundBadge').classList.toggle('good',background.running);
 $('backgroundHelp').textContent=background.running?'Monitor em segundo plano ativo. Pare pelo botão ou pela notificação. O sistema ainda pode suspender a execução.':background.requested?'Iniciando monitor de controle…':'Ative para monitorar a luz com outro aplicativo aberto. O Android pedirá permissão e exibirá uma notificação.';
}
function renderLightState(){
 let actual=lightStatus?.actual,level=lightStatus?.actualBrightness??255,source=lightStatus?.actualSource;
 if(!hexValid(actual)&&selected){
  const rgb=(lightStatus?.lights||selected?.lights||[]).find(l=>l.rgb&&/^#[0-9a-fA-F]{8}$/.test(l.state||''));
  if(rgb){level=255;actual='#'+rgb.state.slice(3);source='driver';}
 }
 const known=!!selected&&hexValid(actual);
 const display=known?rgbHex(rgbValues(estimatedColor(actual)).map(v=>v*level/255)):'#34435a';
 const label=known?(source==='driver'?'Lida: ':'Solicitada: ')+actual.toUpperCase():'Luz: sem leitura';
 if(!$('previewLight'))return;$('previewLight').style.background=display;$('previewLight').style.boxShadow=known&&display!=='#000000'?'0 0 13px '+display:'none';
 $('actualLightDot').style.background=display;$('actualLightDot').style.boxShadow=known&&display!=='#000000'?'0 0 8px '+display:'none';
 $('actualLightText').textContent=label;
 $('actualLightDot').title='Estimativa visual: '+display;
 let text=known?(source==='driver'?'Cor lida do Android: ':'Último comando (sem leitura): ')+actual.toUpperCase():'Cor lida do Android: indisponível.';
 if(lightStatus?.savedArgb)text+='\nCor salva (ARGB): '+lightStatus.savedArgb;
 if(lightStatus?.session)text+=' · sessão ativa';
 if(known)text+='\nEstimativa visual: '+display;
 const sync=$('colorSyncStatus');sync.hidden=!selected;
 if(selected){
  let mode=lightStatus?.ruleApp?'Regra de aplicativo: '+(appNames[lightStatus.ruleApp]||lightStatus.ruleApp):'Cor base: '+profile.color;
  if(!lightStatus?.ruleApp&&lightStatus?.effect&&lightStatus.effect!=='steady')mode+=' · '+$('effect').selectedOptions[0]?.textContent;
  sync.textContent=mode+(lightStatus?.readbackMismatch?'\nA leitura do driver diverge do comando. Confira a luz física e use Reenviar cor se necessário.':'');
  sync.classList.toggle('bad',!!lightStatus?.readbackMismatch);
 }
 $('actualRgbStatus').textContent=text;
}
function queueLight(){
 clearTimeout(rgbTimer);
 if(rgbCapable()&&profile.autoRgb)rgbTimer=setTimeout(()=>applyLight(),220);
}
function setColor(color,send=true){if(!profile||!hexValid(color))return;profile.color=color.toUpperCase();pendingColorSelection=true;save();updateHardware();if(send)queueLight()}
function updateHardware(){
 if(!profile)return;
 const rgb=rgbCapable(),vib=selected?.vibration===true;
 $('rgbBadge').textContent=selected?(rgb?'RGB EXPOSTO':'INDISPONÍVEL'):'SEM CONTROLE';$('rgbBadge').classList.toggle('good',rgb);
 $('vibBadge').textContent=selected?(vib?'DETECTADA':'INDISPONÍVEL'):'SEM CONTROLE';$('vibBadge').classList.toggle('good',vib);
 $('rgbHelp').textContent=selected?(rgb?'O Android expõe '+selected.rgb+' luz(es) ou canais. A leitura do driver não confirma a cor física.':'O Android não oferece controle RGB para este dispositivo. A cor abaixo é apenas uma prévia do perfil.'):'O acesso depende do driver e do Android 12 ou superior.';
 $('vibEnabled').checked=profile.vibration;$('vibEnabled').disabled=!selected;$('vibStrength').value=profile.strength;$('vibStrength').disabled=!selected||!profile.vibration;$('vibValue').textContent=profile.strength+'%';
 $('vibTest').disabled=!vib||!profile.vibration;$('vibStop').disabled=!vib;
 for(const id of ['applyRgb','offRgb','restoreRgb','readRgb','lightTarget'])$(id).disabled=!rgb;
 for(const id of ['colorPicker','channelR','channelG','channelB','brightness','autoRgb','brightnessMode','channelOrder','gainR','gainG','gainB','clearRgb'])$(id).disabled=!selected;
 for(const b of document.querySelectorAll('[data-test-color]'))b.disabled=!rgb;
 $('export').disabled=!selected;$('import').disabled=!selected;$('resetAll').disabled=!selected;
 $('colorPicker').value=profile.color;$('colorHex').textContent=profile.color;
 $('brightness').value=profile.brightness;$('brightnessValue').textContent=profile.brightness+'%';
 $('autoRgb').checked=profile.autoRgb;$('clearRgb').checked=false;$('channelOrder').value=profile.order;$('brightnessMode').value=profile.brightnessMode;$('lightModel').value=profile.lightModel;
 const vals=rgbValues(profile.color);
 for(const [i,c] of ['R','G','B'].entries()){
  $('channel'+c).value=vals[i];$('val'+c).textContent=vals[i];
  $('gain'+c).value=profile.gains[c];$('gain'+c+'Val').textContent=profile.gains[c]+'%';
 }
 const preview=rgbHex(vals.map(v=>v*profile.brightness/100));
 $('largeLight').style.background=preview;$('largeLight').style.boxShadow=profile.brightness===0||preview==='#000000'?'none':'0 0 22px '+preview;
 $('restoreOnConnect').checked=profile.restoreLight;$('restoreOnConnect').disabled=!rgb;
 $('effect').disabled=!rgb;$('quickRecover').disabled=!rgb;$('whiteTest').disabled=!rgb;$('retryLight').disabled=!rgb;$('applyDraft').disabled=!rgb;$('effect').value=lightStatus?.effect||optionData().effect||'steady';$('saveColor').disabled=!selected;renderFavorites();renderFadeSettings();
 renderLightState();
 for(const sw of document.querySelectorAll('.swatch')){sw.classList.toggle('selected',sw.dataset.color===profile.color.toUpperCase());sw.disabled=!selected}
 const lights=(selected?.lights||[]).filter(l=>l.rgb||l.channel>=0);
 if(lightTarget!==-1&&!lights.some(l=>l.id===lightTarget))lightTarget=-1;
 const target=$('lightTarget');
 const hash=lights.map(l=>l.id+':'+l.name).join('|');
 if(target.dataset.hash!==hash){target.dataset.hash=hash;target.replaceChildren(new Option('Todas as luzes',-1));lights.forEach(l=>target.append(new Option((l.name||'Luz '+l.id)+(l.channel>=0?' · '+['R','G','B'][l.channel]:' · RGB'),l.id)))}
 target.value=lightTarget;
}
function updateTouchDevices(data){
 if(data?.padId!==undefined&&data.padId!==(selected?.id??-1))return;
 touchNodes=Array.isArray(data?.nodes)?data.nodes:[];
 touchDetected=data?.detected===true;
 if(profile?.touch?.source){
  const src=profile.touch.source;
  touchNode=touchNodes.find(n=>n.name===src.name&&n.vendor===src.vendor&&n.product===src.product)?.id??-1;
 }else touchNode=-1;
 renderTouch();syncTouchMode();
}
function syncTouchMode(){
 if(!profile)return;
 const sig=[selected?.id??-1,profile.touch.enabled,tab==='touch',touchNode].join('|');
 if(sig===touchModeSignature)return;
 touchModeSignature=sig;
 if(Native&&typeof Native.touchMode==='function')call('touchMode',profile.touch.enabled,tab==='touch',touchNode);
}
function resetTouchCursor(render=true){
 touchCursor={x:.5,y:.5,clicks:0,last:'—',buttons:0,start:null};touchVirtual.clear();clearTimeout(touchFlashTimer);
 if(render){$('touchEvent').textContent='Nenhum evento recebido neste teste.';renderTouchCursor();scheduleDraw();}
}
function renderTouchCursor(){
 $('touchCursor').style.left=(touchCursor.x*100)+'%';$('touchCursor').style.top=(touchCursor.y*100)+'%';
 $('touchPosition').textContent=Math.round(touchCursor.x*100)+'% · '+Math.round(touchCursor.y*100)+'%';
 $('touchClickCount').textContent=String(touchCursor.clicks);$('touchOutput').textContent=touchCursor.last;
}
function renderTouch(){
 if(!profile)return;
 const t=profile.touch,detected=touchDetected||touchNode>=0||touchSeen;
 $('touchBadge').textContent=!selected?'SEM CONTROLE':detected?'DETECTADO':'NÃO EXPOSTO';
 $('touchBadge').classList.toggle('good',!!selected&&detected);
 $('touchPanelState').textContent=!selected?'TOUCHPAD —':!t.enabled?'TOQUE OFF':detected?'TOQUE ATIVO':'SEM TOQUE';
 $('touchPanelState').classList.toggle('good',!!selected&&t.enabled&&detected);
 $('touchEnabledBadge').textContent=t.enabled?'ATIVO NO PERFIL':'DESATIVADO';$('touchEnabledBadge').classList.toggle('good',t.enabled);
 $('touchLiveBadge').textContent=!t.enabled?'BLOQUEADO':touchSeen?'RECEBENDO':'AGUARDANDO';$('touchLiveBadge').classList.toggle('good',t.enabled&&touchSeen);
 $('touchHelp').textContent=!selected?'Conecte um controle.':detected?'Uma fonte de toque ou mouse foi encontrada. Mova o dedo e teste os cliques.':'O Android não expôs uma fonte de toque associada. Você pode escolher uma fonte externa ou testar outra conexão.';
 $('touchEnabled').checked=t.enabled;$('touchSpeed').value=t.speed;$('touchSpeedValue').textContent=(t.speed/100).toFixed(2)+'×';
 $('touchInvertX').checked=t.invertX;$('touchInvertY').checked=t.invertY;$('touchTap').checked=t.tap;
 $('touchPrimary').value=t.primary;$('touchSecondary').value=t.secondary;
 $('touchKeyLabel').textContent=t.key===null?'Não definido':(keyNames[t.key]||extraNames[t.key]||'KEYCODE '+t.key);
 $('touchCaptureKey').textContent=touchKeyListening?'Pressione o clique físico…':'Identificar clique físico do touchpad';
 const opt=$('touchSource'),hash=touchNodes.map(n=>n.id+':'+n.name+':'+n.associated).join('|');
 if(opt.dataset.hash!==hash){opt.dataset.hash=hash;opt.replaceChildren(new Option('Detecção automática',-1));touchNodes.forEach(n=>opt.append(new Option((n.associated?'Controle · ':'Externo · ')+n.name+' ('+n.source+')',n.id)))}
 opt.value=touchNode;
 for(const id of ['touchSource','touchEnabled','touchSpeed','touchInvertX','touchInvertY','touchTap','touchPrimary','touchSecondary','touchRefresh','touchCaptureKey','touchClearKey','touchResetCursor'])$(id).disabled=!selected;
 $('touchSurfaceLabel').textContent=!selected?'Conecte um controle':!t.enabled?'Touchpad desativado no perfil':touchSeen?'Entrada física recebida':'Mova o dedo no touchpad';
 renderTouchCursor();
}
function clickName(action){return {left:'Esquerdo',right:'Direito',middle:'Meio',none:'Ignorado'}[action]||displayName(Number(action))}
function touchClick(kind){
 if(!profile.touch.enabled)return;
 const action=kind==='secondary'?profile.touch.secondary:profile.touch.primary;
 touchCursor.clicks++;touchCursor.last=clickName(action);$('touchCursor').classList.add('clicked');clearTimeout(touchFlashTimer);
 if(/^\d+$/.test(action))touchVirtual.add(Number(action));
 touchFlashTimer=setTimeout(()=>{$('touchCursor').classList.remove('clicked');touchVirtual.clear();scheduleDraw()},220);
 renderTouchCursor();scheduleDraw();
}
function processTouch(data){
 if(!selected||data.id!==selected.id)return;
 if(!touchSeen){touchSeen=true;renderTouch()}
 const t=profile.touch;
 $('touchEvent').textContent=(data.name||'Touchpad')+' · '+(data.source||'ponteiro')+'\nΔX '+Number(data.dx||0).toFixed(1)+' · ΔY '+Number(data.dy||0).toFixed(1)+' · botões '+(data.buttons||0);
 if(!t.enabled){touchCursor.buttons=data.buttons||0;touchCursor.start=null;return}
 const sx=(t.invertX?-1:1)*t.speed/100,sy=(t.invertY?-1:1)*t.speed/100;
 const w=Math.max(180,$('touchSurface').clientWidth||320),h=Math.max(110,$('touchSurface').clientHeight||180);
 const dx=Number(data.dx)||0,dy=Number(data.dy)||0;
 touchCursor.x=clamp(touchCursor.x+dx*sx/w,0.025,.975);touchCursor.y=clamp(touchCursor.y+dy*sy/h,.045,.955);
 const buttons=data.buttons||0,rising=buttons&~touchCursor.buttons;
 if(rising&1)touchClick('primary');if(rising&2)touchClick('secondary');if(rising&4)touchClick('secondary');
 if(rising)touchCursor.start=null;
 const isTouch=data.source==='Touchpad'||data.source==='Toque'||data.source==='Navegação tátil';
 if(data.action===0&&!buttons&&isTouch)touchCursor.start={time:data.time||Date.now(),travel:0};
 if(touchCursor.start)touchCursor.start.travel+=Math.hypot(dx,dy);
 if(data.action===1&&touchCursor.start){
   if(t.tap&&!buttons&&(data.time||Date.now())-touchCursor.start.time<450&&touchCursor.start.travel<18)touchClick('primary');
   touchCursor.start=null;
 }
 if(data.action===3)touchCursor.start=null;
 touchCursor.buttons=buttons;
 renderTouchCursor();
}
function refreshTouch(){
 if(!selected)return;
 try{if(Native&&typeof Native.touchDevices==='function')updateTouchDevices(JSON.parse(Native.touchDevices(selected.id)));else updateTouchDevices(selected.touchpad||{nodes:[],detected:false});}catch(e){toast('Falha ao detectar o touchpad.',true)}
}
function updateAudio(data){
 audioOutputs=Array.isArray(data?.outputs)?data.outputs:[];
 if(audioSelected!==null&&!audioOutputs.some(x=>x.id===audioSelected))audioSelected=null;
 renderAudio();
}
function isControllerAudio(o){
 const n=(o.name||'').toLowerCase();
 const padName=(selected?.name||'').toLowerCase();
 return (o.usb||o.bluetooth)&&(n.includes('wireless controller')||n.includes('dualshock')||n.includes('gamepad')||n.includes('controller')||(padName.length>4&&n.includes(padName)));
}
function renderAudio(){
 const matches=audioOutputs.filter(isControllerAudio),external=audioOutputs.filter(o=>o.usb||o.bluetooth);
 const opts=$('audioOutputs');opts.replaceChildren(new Option('Selecione uma saída',''));
 audioOutputs.forEach(o=>opts.append(new Option((isControllerAudio(o)?'Possível controle · ':'')+(o.name||'Áudio')+' — '+o.type,o.id)));
 if(audioSelected===null && matches.length===1)audioSelected=matches[0].id;
 opts.value=audioSelected??'';
 opts.disabled=audioOutputs.length===0;
 const output=audioOutputs.find(o=>o.id===audioSelected);
 $('audioTest').disabled=!output||!(output.usb||output.bluetooth);$('speakerTest').disabled=$('audioTest').disabled;
 $('audioBadge').textContent=matches.length?'POSSÍVEL CONTROLE':external.length?'SAÍDA EXTERNA':'ÁUDIO NÃO DETECTADO';
 $('audioBadge').classList.toggle('good',matches.length>0);
 $('audioHint').textContent=matches.length?'Uma saída de áudio com nome semelhante ao controle foi encontrada. Teste o alto-falante ou o P2.':external.length?'Há saídas Bluetooth ou USB, mas nenhuma foi identificada claramente como áudio do controle. Selecione a saída correta para testar.':'Nenhuma saída de áudio do controle foi detectada. Um controle conectado como gamepad pode não oferecer áudio via Bluetooth.';
 const list=$('audioList');list.replaceChildren();
 if(!audioOutputs.length){list.textContent='Nenhuma saída detectada.';return;}
 for(const o of audioOutputs){
  const row=document.createElement('div');row.className='audio-item';
  const body=document.createElement('div');const name=document.createElement('b');name.textContent=o.name||'Dispositivo';const type=document.createElement('small');type.textContent=o.type;body.append(name,type);
  const tag=document.createElement('span');tag.className='tag'+(isControllerAudio(o)?' good':'');tag.textContent=isControllerAudio(o)?'POSSÍVEL CONTROLE':o.usb?'USB':o.bluetooth?'BT':'LOCAL';row.append(body,tag);list.append(row)
 }
}
function renderCalibration(){
 const sw=!!calibration;$('calCancel').hidden=!sw;$('calAction').textContent=sw?'Finalizar calibração':'Registrar centro';
 $('calStatus').textContent=sw?'EM ANDAMENTO':Object.keys(profile.cal||{}).length?'CALIBRADO':'PRONTO';
 $('calStatus').classList.toggle('good',sw||Object.keys(profile.cal||{}).length>0);
 $('calDescription').textContent=sw?'Gire os dois analógicos por todo o alcance. Ao terminar, toque em Finalizar.':'Corrija o centro e normalize a amplitude dos analógicos no perfil. Mova os dois analógicos antes de começar.';
 $('calProgress').style.width=sw?'15%':Object.keys(profile.cal||{}).length?'100%':'0%';
}
function beginCalibration(){
 let targets=roles.slice(0,4).filter(r=>axisInfo(profile.axes[r]));
 if(!targets.length){toast('Nenhum eixo de analógico foi detectado.',true);return}
 if(targets.some(r=>!Number.isFinite(raw[profile.axes[r]]))){toast('Mova os analógicos uma vez e solte antes de registrar.',true);return}
 let map={};for(const role of targets){const v=raw[profile.axes[role]];map[role]={center:v,min:v,max:v}}
 calibration=map;renderCalibration();toast('Centro registrado. Gire os analógicos até os limites.');
}
function collectCalibration(){
 if(!calibration)return;
 let count=0,complete=0;
 for(const [role,c] of Object.entries(calibration)){
  const v=raw[profile.axes[role]],a=axisInfo(profile.axes[role]);if(!Number.isFinite(v)||!a)continue;
  c.min=Math.min(c.min,v);c.max=Math.max(c.max,v);let span=a.max-a.min;count++;
  if(c.center-c.min>span*.12&&c.max-c.center>span*.12)complete++;
 }
 $('calProgress').style.width=(15+(count?complete/count:0)*85)+'%';
}
function finishCalibration(){
 let result={};
 for(const [role,c] of Object.entries(calibration)){
  const a=axisInfo(profile.axes[role]),span=a.max-a.min;
  if(c.center-c.min<=span*.12||c.max-c.center<=span*.12){toast('Leve todos os analógicos até os limites para completar a calibração.',true);return}
  result[role]=c;
 }
 profile.cal=result;calibration=null;save();renderCalibration();scheduleDraw();toast('Calibração salva neste perfil.');
}
function cancelCalibration(){calibration=null;renderCalibration();toast('Calibração cancelada.')}
function highlightKey(code){let el=$('mapping-'+code);if(el){document.querySelectorAll('.mapping-row.highlight').forEach(v=>v.classList.remove('highlight'));el.classList.add('highlight');el.scrollIntoView({behavior:'smooth',block:'center'});}}
window.nativeEvent=function(type,data){
 if(type==='devices'){updateDevices(data);return}
 if(type==='audio'){updateAudio(data);return}
 if(type==='background'){updateBackground(data);return}
 if(type==='touchDevices'){updateTouchDevices(data);return}
 if(type==='touch'){processTouch(data);return}
 if(type==='result'){
  if(data.type==='audio'){const e=$('audioResult');e.textContent=data.message;e.classList.toggle('good',data.ok);e.classList.toggle('bad',!data.ok)}
  if(data.type==='light'&&!data.ok)$('rgbDiagnostic').textContent=data.message;
  toast(data.message,!data.ok);return
 }
 if(type==='lightState'){
  if(!selected||data.id!==selected.id)return;
  lightStatus=data;selected.lightStatus=data; $('effect').value=data.effect||optionData().effect||'steady';renderFadeSettings();$('activeApp').textContent='Aplicativo detectado: '+(appNames[data.activePackage]||data.activePackage||'—')+' · '+(data.detection||'—')+(data.ruleApp?'\nRegra ativa: '+(appNames[data.ruleApp]||data.ruleApp):'')+(data.failed?'\nFalha de envio: use Reenviar cor.':'');
  if(typeof data.restore==='boolean'&&data.restore!==profile.restoreLight){profile.restoreLight=data.restore;$('restoreOnConnect').checked=data.restore;save();}
  if(Array.isArray(data.lights))selected.lights=data.lights;
  renderLightState();
  const lines=[];
  if(data.sent)lines.push('Comando ARGB: '+data.sent);
  else if(lastLightCommand)lines.push('Último comando: '+lastLightCommand);
  for(const l of data.lights||[])if(l.rgb||l.channel>=0)lines.push((l.name||'Luz '+l.id)+': '+(l.state||'sem leitura'));
  lines.push('Estado lido do driver; não confirma a cor física.');
  $('rgbDiagnostic').textContent=lines.join('\n');return;
 }
 if(type==='clear'){physical.clear();raw={};touchCursor.buttons=0;touchCursor.start=null;scheduleDraw();return}
 if(!selected||data.id!==selected.id)return;
 if(type==='motion'){
  const prev=new Set(allPressed());Object.assign(raw,data.axes);collectCalibration();
  const after=allPressed(),newKey=[...after].find(k=>!prev.has(k));if(newKey!==undefined){lastCode=newKey;$('mappingLast').textContent=displayName(newKey);if(listening){listening=false;$('listenBtn').textContent='Localizar botão';highlightKey(newKey)}}
 }else if(type==='key'){
  if(data.down&&!data.repeat){recordEvent(data);
   if(touchKeyListening){profile.touch.key=data.code;touchKeyListening=false;save();renderTouch();toast('Clique físico identificado: '+displayName(data.code));}
   if(profile.touch.key===data.code)touchClick('primary');
  }
  if(data.down){physical.add(data.code);if(!data.repeat){lastCode=data.code;if(!commonKeys.includes(data.code)&&!extraNames[data.code]){extraNames[data.code]=keyNames[data.code]||data.name;renderMapping()}if(!keyNames[data.code]&&!extraNames[data.code]){extraNames[data.code]=(data.name||'Botão '+data.code).replace('KEYCODE_','');renderMapping()}$('mappingLast').textContent=displayName(data.code);if(listening){listening=false;$('listenBtn').textContent='Localizar botão';highlightKey(data.code)}}}
  else physical.delete(data.code);
 }
 scheduleDraw();
};
document.querySelectorAll('.nav').forEach(b=>b.onclick=()=>{tab=b.dataset.target;document.querySelectorAll('.nav').forEach(x=>x.classList.toggle('active',x===b));document.querySelectorAll('.screen').forEach(s=>s.classList.toggle('active',s.id===tab));window.scrollTo(0,0);if(tab==='buttons')renderMapping();if(tab==='apps')loadApps();studioInfo();if(tab==='touch'){refreshTouch();renderTouch()}syncTouchMode();if(tab==='audio'){renderAudio();if(Native&&typeof Native.refreshAudio==='function')call('refreshAudio')}scheduleDraw()});
$('devices').onchange=()=>{setDevice(devices.find(x=>x.id===Number($('devices').value)));updateDevices({devices})};
function openBluetooth(){
 if(Native&&typeof Native.bluetooth==='function'){try{Native.bluetooth();return}catch(e){}}
 window.location.href='padstudio://bluetooth';
}
$('connect').onclick=$('connectTop').onclick=openBluetooth;
$('refresh').onclick=()=>{if(Native){call('refresh');toast('Buscando controles reconhecidos…')}else toast('Abra este aplicativo no Android.',true)};
$('deadzone').oninput=()=>{profile.deadzone=Number($('deadzone').value);$('deadValue').textContent=profile.deadzone+'%';save();scheduleDraw()};
$('sensitivity').oninput=()=>{profile.sensitivity=Number($('sensitivity').value);$('sensValue').textContent=(profile.sensitivity/100).toFixed(2)+'×';save();scheduleDraw()};
$('calAction').onclick=()=>calibration?finishCalibration():beginCalibration();
$('calCancel').onclick=cancelCalibration;
$('resetCal').onclick=()=>{if(confirm('Restaurar calibração e eixos?')){let p=defaults(selected);for(const k of ['axes','cal','deadzone','sensitivity','invert'])profile[k]=p[k];calibration=null;save();renderSettings();scheduleDraw();toast('Calibração restaurada.')}};
$('listenBtn').onclick=()=>{listening=!listening;$('listenBtn').textContent=listening?'Pressione um botão…':'Localizar botão'};
$('resetMap').onclick=()=>{if(confirm('Restaurar as funções dos botões?')){profile.map={};save();renderMapping();scheduleDraw();toast('Botões restaurados.')}};
const colors=[
 ['#FF0000','Vermelho puro'],['#00FF00','Verde puro'],['#0000FF','Azul puro'],['#FFFF00','Amarelo'],['#00FFFF','Ciano'],['#FF00FF','Magenta'],['#FFFFFF','Branco'],['#000000','Apagado'],
 ['#FF4000','Laranja'],['#FF2000','Laranja intenso'],['#FF6000','Âmbar'],['#FFB000','Dourado'],['#80FF00','Lima'],['#00FF80','Verde água'],['#0080FF','Azul celeste'],['#4000FF','Índigo'],['#8000FF','Violeta'],['#FF0080','Rosa'],['#FFCC80','Branco quente'],['#FFF3DB','Branco marfim'],['#E6F0FF','Branco frio'],['#FF5B20','Coral'],['#FF4500','Laranja vermelho'],['#FFAE42','Mel'],['#FFC000','Ouro'],['#DFFF00','Limão'],['#65FF00','Verde neon'],['#00B85A','Esmeralda'],['#00FFC0','Turquesa'],['#009999','Petróleo'],['#33BBFF','Gelo'],['#0066FF','Azul elétrico'],['#001E99','Azul profundo'],['#5A00C8','Roxo'],['#BE66FF','Lavanda'],['#EE22AA','Fúcsia'],['#FF4080','Rosa neon'],['#FFB0C0','Rosa pastel'],['#AA0015','Carmim'],['#B02030','Vinho'],['#F5E0A0','Champanhe']
];
colors.forEach(([c,name])=>{let b=document.createElement('button');b.className='swatch';b.style.background=c;b.dataset.color=c;b.title=name;b.setAttribute('aria-label',name+' '+c);b.onclick=()=>{setColor(c,false);if(profile.autoRgb)applyLight()};$('swatches').append(b)});
$('colorPicker').oninput=()=>setColor($('colorPicker').value);
$('colorPicker').onchange=()=>{setColor($('colorPicker').value,false);if(profile.autoRgb)applyLight()};
for(const c of ['R','G','B']){
 $('channel'+c).oninput=()=>setColor(rgbHex(['R','G','B'].map(k=>Number($('channel'+k).value))));
 $('channel'+c).onchange=()=>{if(profile.autoRgb)applyLight()};
 $('gain'+c).oninput=()=>{profile.gains[c]=Number($('gain'+c).value);save();updateHardware();queueLight()};
}
$('brightness').oninput=()=>{profile.brightness=Number($('brightness').value);save();updateHardware();queueLight()};
$('brightness').onchange=()=>{if(profile.autoRgb)applyLight()};
$('channelOrder').onchange=()=>{profile.order=$('channelOrder').value;save();if(profile.autoRgb)applyLight()};
$('brightnessMode').onchange=()=>{profile.brightnessMode=$('brightnessMode').value;save();queueLight()};
$('autoRgb').onchange=()=>{profile.autoRgb=$('autoRgb').checked;save();if(!profile.autoRgb)clearTimeout(rgbTimer)};

$('lightTarget').onchange=()=>{lightTarget=Number($('lightTarget').value);queueLight()};
$('applyRgb').onclick=()=>applyLight();
$('offRgb').onclick=()=>{setEffect('steady');profile.color='#000000';save();updateHardware();applyLight(null,true)};
$('restoreRgb').onclick=()=>{clearTimeout(rgbTimer);profile.restoreLight=false;save();updateHardware();call('restoreLight')};
$('restoreOnConnect').onchange=()=>{profile.restoreLight=$('restoreOnConnect').checked;save();if(selected)call('setRestore',selected.id,profile.restoreLight)};
function renderFadeSettings(){
 const effect=$('effect').value,show=effect==='breath'||effect==='charge';
 $('fadeSettings').hidden=!show;
 if(!show)return;
 const cfg=optionData();
 const period=lightStatus?.fadePeriod??cfg.fadePeriod??4000,interval=lightStatus?.fadeInterval??cfg.fadeInterval??20,blackout=lightStatus?.fadePolicyVersion===2?!!lightStatus.fadeBlackout:cfg.fadePolicyVersion===2?!!cfg.fadeBlackout:false;
 $('fadePeriod').value=String(period);$('fadeInterval').value=String(interval);$('fadeBlackout').checked=blackout;
 for(const id of ['fadePeriod','fadeInterval','fadeBlackout'])$(id).disabled=!rgbCapable();
 const fill=$('fadeDemoFill');fill.style.background=profile.color;fill.style.color=profile.color;fill.style.setProperty('--fade-period',Math.max(period,(lightStatus?.fadeActualInterval||interval)*200)+'ms');fill.style.setProperty('--fade-floor','0');
 $('fadeLive').textContent=lightStatus?.fadeActive?String(lightStatus.fadePercent??100)+'% · '+Math.round(1000/(lightStatus.fadeActualInterval||interval))+'/s':'100%';
}
function pushFadeOptions(){
 if(!rgbCapable())return;
 const period=+$('fadePeriod').value,interval=+$('fadeInterval').value,blackout=$('fadeBlackout').checked;
 if(selected)storeOption({fadePeriod:period,fadeInterval:interval,fadeBlackout:blackout,fadePolicyVersion:2});
 if(lightStatus)Object.assign(lightStatus,{fadePeriod:period,fadeInterval:interval,fadeBlackout:blackout,fadePolicyVersion:2});
 if(typeof Native?.fadeOptions==='function')call('fadeOptions',selected.id,period,interval,blackout);
 renderFadeSettings();
}
for(const id of ['fadePeriod','fadeInterval','fadeBlackout'])$(id).onchange=pushFadeOptions;
function setEffect(effect){
 if(!rgbCapable())return;
 pendingColorSelection=false;storeOption({effect});$('effect').value=effect;if(lightStatus)lightStatus.effect=effect;
 if(effect==='breath'||effect==='charge'){renderFadeSettings();pushFadeOptions();}
 if(typeof Native?.effect==='function')call('effect',selected.id,effect);
 if(effect==='steady'&&baseSent)applyLight();
 renderFadeSettings();
}
$('effect').onchange=()=>{const effect=$('effect').value;if(!baseSent&&!lightStatus?.saved)applyLight();setEffect(effect)};
$('batterySettings').onclick=()=>call('batterySettings');
$('notificationSettings').onclick=()=>call('notificationSettings');
function openPermissionGuide(){
 let info={};try{info=JSON.parse(Native.info(selected?.id??-1))}catch(e){}
 $('guideRestrictedStep').hidden=info.windowAvailable===false;
 $('permissionGuide').showModal();
}
$('openPermissionGuide').onclick=openPermissionGuide;
$('appPermissionGuide').onclick=openPermissionGuide;
$('closePermissionGuide').onclick=()=>$('permissionGuide').close();
for(const [id,method] of [['guideAppSettings','appSettings'],['guideRestricted','appSettings'],['guideNotifications','notificationSettings'],['guideUsage','usage'],['guideAccessibility','windowAccess'],['guideBattery','batterySettings']])$(id).onclick=()=>call(method);

$('retryLight').onclick=()=>{if(selected)call('retryLight',selected.id)};
$('quickRecover').onclick=()=>{if(!rgbCapable()){toast('Conecte um controle primeiro.',true);return;}setEffect('steady');call('retryLight',selected.id)};

$('whiteTest').onclick=()=>{setColor('#FFFFFF',false);applyLight()};
$('lightModel').onchange=()=>{profile.lightModel=$('lightModel').value;save();updateHardware();if(profile.autoRgb)applyLight()};
let draftColor='#FFFFFF';
function hsv(hex){
 const [r,g,b]=rgbValues(hex).map(v=>v/255),v=Math.max(r,g,b),d=v-Math.min(r,g,b);
 let h=d===0?0:v===r?((g-b)/d+6)%6:v===g?(b-r)/d+2:(r-g)/d+4;
 return [Math.round(h*60)%360,Math.round(v?d/v*100:0),Math.round(v*100)];
}
function fromHSV(h,s,v){
 s/=100;v/=100;const c=v*s,x=c*(1-Math.abs(h/60%2-1)),m=v-c;
 const arr=h<60?[c,x,0]:h<120?[x,c,0]:h<180?[0,c,x]:h<240?[0,x,c]:h<300?[x,0,c]:[c,0,x];
 return rgbHex(arr.map(x=>(x+m)*255));
}
function refreshDraft(sync=true){
 if(sync){const [h,s,v]=hsv(draftColor);$('draftHue').value=h;$('draftSat').value=s;$('draftVal').value=v;}
 $('draftPicker').value=draftColor;$('draftHex').value=draftColor;
 const cmd=correctedColor(draftColor);$('draftDesired').style.background=draftColor;$('draftDesired').style.boxShadow='0 0 20px '+draftColor;
 $('draftCommand').style.background=cmd;$('draftCommand').style.boxShadow='0 0 20px '+cmd;
 $('draftHexLabel').textContent=draftColor;$('draftCommandLabel').textContent=cmd;
}
$('openStudio').onclick=()=>{draftColor=profile.color;refreshDraft();$('colorStudio').showModal()};
$('draftPicker').oninput=()=>{draftColor=$('draftPicker').value.toUpperCase();refreshDraft()};
$('draftHex').oninput=()=>{if(hexValid($('draftHex').value)){draftColor=$('draftHex').value.toUpperCase();refreshDraft()}};
for(const id of ['draftHue','draftSat','draftVal'])$(id).oninput=()=>{draftColor=fromHSV(+$('draftHue').value,+$('draftSat').value,+$('draftVal').value);refreshDraft(false)};
$('cancelDraft').onclick=()=>$('colorStudio').close();
$('applyDraft').onclick=()=>{setColor(draftColor,false);applyLight();$('colorStudio').close()};

function renderFavorites(){
 const list=$('favorites');list.replaceChildren();
 for(const hex of optionData().favorites||[]){if(!hexValid(hex))continue;
 const row=document.createElement('div');row.className='favorite';const b=document.createElement('button');b.textContent=hex;b.style.borderLeft='10px solid '+hex;b.onclick=()=>{setColor(hex,false);applyLight()};
 const x=document.createElement('button');x.textContent='×';x.onclick=()=>{storeOption({favorites:optionData().favorites.filter(c=>c!==hex)});renderFavorites()};row.append(b,x);list.append(row);}
}
$('saveColor').onclick=()=>{if(!selected)return;storeOption({favorites:[...new Set([...(optionData().favorites||[]),profile.color])].slice(-24)});renderFavorites()};
$('backgroundEnabled').onchange=()=>{const val=$('backgroundEnabled').checked;$('backgroundBadge').textContent=val?'AGUARDANDO':'PARANDO';if(!call('setBackground',val))updateBackground(background)};
$('touchEnabled').onchange=()=>{profile.touch.enabled=$('touchEnabled').checked;save();syncTouchMode();renderTouch()};
$('touchSource').onchange=()=>{const n=touchNodes.find(n=>n.id===Number($('touchSource').value));profile.touch.source=n?{name:n.name,vendor:n.vendor,product:n.product}:null;touchNode=n?.id??-1;touchSeen=false;save();syncTouchMode();renderTouch()};
$('touchSpeed').oninput=()=>{profile.touch.speed=Number($('touchSpeed').value);save();renderTouch()};
for(const [id,key] of [['touchInvertX','invertX'],['touchInvertY','invertY'],['touchTap','tap']])$(id).onchange=()=>{profile.touch[key]=$(id).checked;save();renderTouch()};
for(const [id,key] of [['touchPrimary','primary'],['touchSecondary','secondary']])$(id).onchange=()=>{profile.touch[key]=$(id).value;save();renderTouch()};
$('touchRefresh').onclick=refreshTouch;$('touchResetCursor').onclick=()=>resetTouchCursor();
$('touchSettings').onclick=()=>call('touchSettings');
$('touchCaptureKey').onclick=()=>{touchKeyListening=!touchKeyListening;renderTouch()};
$('touchClearKey').onclick=()=>{profile.touch.key=null;touchKeyListening=false;save();renderTouch()};
$('readRgb').onclick=()=>call('readLights',selected.id);
document.querySelectorAll('[data-test-color]').forEach(b=>b.onclick=()=>{setColor(b.dataset.testColor,false);applyLight(b.dataset.testColor)});
$('audioOutputs').onchange=()=>{audioSelected=$('audioOutputs').value===''?null:Number($('audioOutputs').value);const out=audioOutputs.find(o=>o.id===audioSelected);$('audioTest').disabled=!out||!(out.usb||out.bluetooth);$('speakerTest').disabled=$('audioTest').disabled};
$('refreshAudio').onclick=()=>call('refreshAudio');
function runAudioTest(kind){
 const out=audioOutputs.find(o=>o.id===audioSelected);if(!out||!(out.usb||out.bluetooth))return;
 $('audioResult').className='diagnostic';$('audioResult').textContent=kind==='speaker'?'Desconecte o fone P2 para testar o alto-falante. Enviando bip…':'Conecte o fone P2 ao controle. Enviando bip…';
 call('audioTest',audioSelected,kind);
}
$('audioTest').onclick=()=>runAudioTest('headphone');
$('speakerTest').onclick=()=>runAudioTest('speaker');
$('audioStop').onclick=()=>call('audioStop');
$('audioSettings').onclick=()=>call('audioSettings');
$('vibEnabled').onchange=()=>{profile.vibration=$('vibEnabled').checked;if(!profile.vibration)call('stopVibration');save();updateHardware()};
$('vibStrength').oninput=()=>{profile.strength=Number($('vibStrength').value);$('vibValue').textContent=profile.strength+'%';save()};
$('vibTest').onclick=()=>call('vibrate',selected.id,profile.strength);
$('vibStop').onclick=()=>call('stopVibration');
$('export').onclick=()=>call('share',JSON.stringify(profile,null,2));
$('import').onclick=()=>{$('importText').value='';$('importDialog').showModal()};
$('closeImport').onclick=()=>$('importDialog').close();
$('confirmImport').onclick=()=>{try{let p=JSON.parse($('importText').value);if(p.version!==1)throw Error('version');profile=sanitize(p,selected);save();renderSettings();renderMapping();renderTouch();syncTouchMode();if(rgbCapable())applyLight();scheduleDraw();$('importDialog').close();toast('Perfil importado.')}catch(e){toast('JSON inválido ou versão incompatível.',true)}};
$('resetAll').onclick=()=>{if(confirm('Apagar os ajustes salvos deste controle?')){storeOption({rules:{}});call('rules',selected.id,'{}');baseSent=false;profile=defaults(selected);calibration=null;clearTimeout(rgbTimer);lightStatus=null;call('resetLight',selected.id);touchNode=-1;resetTouchCursor(false);save();renderSettings();renderMapping();renderTouch();syncTouchMode();scheduleDraw();toast('Perfil restaurado.')}};
document.querySelector('details').addEventListener('toggle',scheduleDraw);
startStudio();profile=defaults(null);
try{updateDevices(Native?JSON.parse(Native.devices()):{devices:[]})}catch(e){updateDevices({devices:[]});toast('Não foi possível ler os dispositivos.',true)}
try{if(Native&&typeof Native.audioDevices==='function')updateAudio(JSON.parse(Native.audioDevices()));else updateAudio({outputs:[]})}catch(e){updateAudio({outputs:[]})}
try{if(Native&&typeof Native.backgroundStatus==='function')updateBackground(JSON.parse(Native.backgroundStatus()));else updateBackground({})}catch(e){updateBackground({})}
renderTouch();

$('stopAndExit').onclick=()=>call('stopAndExit');
$('forceStopSettings').onclick=()=>call('appSettings');

function refreshDiagnostic(){
 try{const d=JSON.parse(Native.diagnosticState());$('logEnabled').checked=!!d.enabled;$('logPreview').textContent=d.report||'';}catch(e){}
}
$('logEnabled').onchange=()=>{call('diagnosticEnabled',$('logEnabled').checked);setTimeout(refreshDiagnostic,150)};
$('logView').onclick=()=>{refreshDiagnostic();$('logPreview').hidden=!$('logPreview').hidden};
$('logSave').onclick=()=>call('saveDiagnostic');
$('logShare').onclick=()=>call('shareDiagnostic');
$('logClear').onclick=()=>{if(confirm(typeof translateText==='function'?translateText('Limpar todos os registros?'):'Limpar todos os registros?')){call('clearDiagnostic');refreshDiagnostic()}};
refreshDiagnostic();
document.querySelector('[data-target=settings]').addEventListener('click',refreshDiagnostic);

$('copyPaypal').onclick=()=>call('copyDonationKey');
$('copyPix').onclick=()=>call('copyDonationKey');
