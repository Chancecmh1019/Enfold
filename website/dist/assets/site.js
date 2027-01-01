'use strict';
const valid=['en','zh-TW','ja','ko'];
const match=()=>navigator.languages.map(x=>x.toLowerCase().split('-')[0]).map(x=>({zh:'zh-TW',en:'en',ja:'ja',ko:'ko'})[x]).find(Boolean)||'en';
const read=()=>{try{return localStorage.getItem('enfold-language')||'auto'}catch{return 'auto'}};
const language=document.querySelector('select');
const privacy=document.body.dataset.page==='privacy';
const explicit=document.body.dataset.explicit==='true';
const path=locale=>'/'+locale+'/'+(privacy?'privacy/':'');
function go(locale){location.replace(path(locale)+location.hash)}
if(language){
  language.value=explicit&&read()!=='auto'?document.documentElement.lang:read();
  language.addEventListener('change',()=>{const val=language.value;try{localStorage.setItem('enfold-language',val)}catch{}go(valid.includes(val)?val:match())});
}
if(!explicit){const requested=valid.includes(read())?read():match();if(requested!=='en')go(requested)}
const stage=document.querySelector('.stage');
if(stage){
 const buttons=[...stage.querySelectorAll('button')];
 const screens=[...stage.querySelectorAll('[data-panel]')];
 const show=index=>{
   stage.dataset.screen=String(index);
   buttons.forEach((b,i)=>b.setAttribute('aria-pressed',String(i===index)));
   screens.forEach((p,i)=>p.hidden=i!==index);
 };
 buttons.forEach((button,i)=>button.addEventListener('click',()=>show(i)));
 buttons.forEach((button,i)=>button.addEventListener('keydown',event=>{
   if(event.key!=='ArrowRight'&&event.key!=='ArrowLeft')return;
   event.preventDefault();
   const next=(i+buttons.length+(event.key==='ArrowRight'?1:-1))%buttons.length;
   buttons[next].focus();show(next);
 }));
 if(matchMedia('(pointer:fine) and (prefers-reduced-motion:no-preference)').matches){
   stage.addEventListener('pointermove',event=>{const rect=stage.getBoundingClientRect();stage.style.setProperty('--mx',String((event.clientX-rect.left-rect.width/2)/35)+'px');stage.style.setProperty('--my',String((event.clientY-rect.top-rect.height/2)/35)+'px')});
   stage.addEventListener('pointerleave',()=>{stage.style.removeProperty('--mx');stage.style.removeProperty('--my')});
 }
}
