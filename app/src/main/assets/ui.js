/* Pad4Droid original UI feedback: synthesized short click, no sampled sound files. */
(()=>{
 const key='padstudio.ui.v1';let cfg={sound:true,motion:!matchMedia('(prefers-reduced-motion: reduce)').matches,volume:35};
 try{const saved=JSON.parse(localStorage.getItem(key)||'{}');cfg={...cfg,...saved}}catch(e){}
 cfg.volume=Math.max(0,Math.min(100,Number(cfg.volume)||0));
 let ctx=null,lastSound=0;
 const $=id=>document.getElementById(id);
 function update(){
  document.body.classList.toggle('reduce-motion',!cfg.motion);document.body.classList.toggle('motion-override',cfg.motion);
  $('uiMotion').checked=cfg.motion;$('uiSound').checked=cfg.sound;$('uiVolume').value=cfg.volume;$('uiVolumeLabel').textContent=cfg.volume+'%';
  $('uiSoundTest').disabled=!cfg.sound;$('uiVolume').disabled=!cfg.sound;
  try{localStorage.setItem(key,JSON.stringify(cfg))}catch(e){}
 }
 function clickSound(kind='tap'){
  if(!cfg.sound||cfg.volume===0||document.hidden)return;
  const now=performance.now();if(now-lastSound<45)return;lastSound=now;
  try{
   const C=window.AudioContext||window.webkitAudioContext;if(!C)return;
   ctx??=new C();if(ctx.state==='suspended')ctx.resume().catch(()=>{});
   const t=ctx.currentTime,o=ctx.createOscillator(),g=ctx.createGain();
   o.type='sine';o.frequency.setValueAtTime(kind==='nav'?740:1100,t);o.frequency.exponentialRampToValueAtTime(kind==='nav'?330:480,t+.044);
   g.gain.setValueAtTime(.0001,t);g.gain.exponentialRampToValueAtTime(.085*cfg.volume/100+.0001,t+.004);g.gain.exponentialRampToValueAtTime(.0001,t+.052);
   o.connect(g).connect(ctx.destination);o.start(t);o.stop(t+.06);o.onended=()=>{o.disconnect();g.disconnect()};
  }catch(e){}
 }
 $('uiMotion').onchange=()=>{cfg.motion=$('uiMotion').checked;update()};
 $('uiSound').onchange=()=>{cfg.sound=$('uiSound').checked;update();if(cfg.sound)clickSound()};
 $('uiVolume').oninput=()=>{cfg.volume=+$('uiVolume').value;update()};
 $('uiVolume').onchange=()=>clickSound();
 $('uiSoundTest').onclick=()=>clickSound();
 document.addEventListener('click',e=>{
  const b=e.target.closest?.('button');
  if(!b||b.disabled)return;
  if(cfg.motion){
   b.classList.remove('ui-tap');void b.offsetWidth;b.classList.add('ui-tap');
   b.addEventListener('animationend',()=>b.classList.remove('ui-tap'),{once:true});
  }
  if(b.id!=='uiSoundTest')clickSound(b.classList.contains('nav')?'nav':'tap');
 },true);
 document.addEventListener('change',e=>{
  const target=e.target;if(target.id==='uiSound'||target.id==='uiVolume'||target.id==='uiMotion')return;
  if(target.matches('select,input[type=checkbox],input[type=radio]'))clickSound();
 });
 update();
})();
