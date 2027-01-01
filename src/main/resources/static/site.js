import {departments,guide} from '/guide.mjs?v=4';
const $=s=>document.querySelector(s);
const request=async(path,body)=>{
 const res=await fetch(path,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
 return res.json();
};
const shelf=$('#shelves');
for(const item of departments){
 const tile=document.createElement('details');tile.className='department';
 tile.innerHTML='<summary><span class="shelfArt" style="--tone:'+item.color+'"><svg viewBox="0 0 64 64" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.45" stroke-linejoin="round" stroke-linecap="round">'+item.icon+'</svg></span><span class="shelfText">'+item.name+' <b aria-hidden="true">+</b></span></summary><div class="detail"><p>'+item.description+'</p><button type="button">Ask about '+item.name.toLowerCase()+'</button></div>';
 tile.querySelector('button').dataset.question='Tell me about '+item.name;
 shelf.append(tile);
}
let settings={chat:false,contact:false,siteKey:''};
const tokens={};const widgets={};
const checks=async()=>{
 if(!settings.siteKey)return;
 if(!window.turnstile){
 await new Promise((resolve,reject)=>{const sc=document.createElement('script');sc.src='https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit';sc.onload=resolve;sc.onerror=reject;document.head.append(sc);});
 }
 for(const [id,on] of [['chat',settings.chat],['contact',settings.contact]]){if(!on||widgets[id]!==undefined)continue;
 widgets[id]=turnstile.render('#'+id+'Check',{sitekey:settings.siteKey,action:id,callback:t=>tokens[id]=t,'expired-callback':()=>delete tokens[id]});
 }
};
fetch('/api/settings').then(r=>{if(!r.ok)throw Error();return r.json()}).then(async cfg=>{
 settings=cfg;
 if(settings.contact)$("#messageStatus").textContent="";
 if(settings.chat){$('#chatMode').textContent='AI shopping guide · no live inventory';$('#chatPrivacy').firstChild.textContent='Questions are processed by OpenAI. Please don’t share personal information. ';}
 if(!settings.contact){$('#messageStatus').textContent='Online messages aren’t enabled yet. Please call (775) 357-9631.';}
 await checks();
}).catch(()=>{settings={chat:false,contact:false}; $("#chatMode").textContent="Selection guide · no live inventory";$("#messageStatus").textContent="Online messages are unavailable. Please call (775) 357-9631.";});
const chat=$('#chat'),input=$('#question'),log=$('#chatMessages');
function open(){if(!chat.open)chat.showModal();input.focus();}
function bubble(value,who){const p=document.createElement('p');p.className=who;p.textContent=value;log.append(p);log.scrollTop=log.scrollHeight;}
async function ask(s){
 const button=$('#chatForm button');if(button.disabled)return;
 if(settings.chat&&!tokens.chat){input.value=s;bubble('Complete the security check below, then tap Send.','bot');return;}
 button.disabled=true;bubble(s,'customer');input.value='';
 try{if(settings.chat){
 const r=await request('/api/chat',{question:s,token:tokens.chat});
 bubble(r.answer||r.error||guide(s),'bot');
 }else bubble(guide(s),'bot');
 }catch{bubble(guide(s),'bot');}finally{button.disabled=false;if(widgets.chat!==undefined){delete tokens.chat;turnstile.reset(widgets.chat);}}
}
document.addEventListener('click',e=>{
 const b=e.target.closest('[data-question],[data-open-chat]');if(!b)return;
 open();if(b.dataset.question)ask(b.dataset.question);
});
$('#closeChat').onclick=()=>chat.close();$('#teamLink').onclick=()=>chat.close();
$('#chatForm').onsubmit=e=>{e.preventDefault();if(input.value.trim())ask(input.value.trim());};
$('#messageForm').onsubmit=async e=>{
 e.preventDefault();const status=$('#messageStatus');if(!settings.contact){status.textContent='Online messages aren’t enabled yet. Please call (775) 357-9631.';return;}
 if(!tokens.contact){status.textContent='Complete the security check, then send your message.';return;}
 const form=e.currentTarget,b=form.querySelector('button');b.disabled=true;status.textContent='Sending…';
 try{const r=await request('/api/contact',{...Object.fromEntries(new FormData(form)),token:tokens.contact});if(r.ok)form.reset();status.textContent=r.ok?'Message sent. We’ll reply to the email address you provided.':r.error;}
 catch{status.textContent='Message could not be sent. Please try again or call (775) 357-9631.';}
 finally{b.disabled=false;if(widgets.contact!==undefined){delete tokens.contact;turnstile.reset(widgets.contact);}}
};
$('#messageForm button').disabled=false;
$('#chatForm button').disabled=false;
