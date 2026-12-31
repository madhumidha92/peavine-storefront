import {cart,total,update} from '/pickup-store.mjs?v=6';
const $=id=>document.getElementById(id);
const form=$('pickupForm'),status=$('pickupStatus'),button=form.querySelector('button'),area=$('cartItems');
let items=cart(),ready=false,sending=false,checked='',checkId=null,requestKey=null,requestFingerprint='';
const phone='(775) 357-9631';
function render(){
    area.replaceChildren();
    if(!items.length){
        const p=document.createElement('p');p.textContent='Your pickup list is empty.';area.append(p);
    }
    for(const entry of items){
        const line=document.createElement('div');line.className='cartLine';
        const name=document.createElement('strong');name.textContent=entry.name;
        const quantity=document.createElement('select');quantity.setAttribute('aria-label','Quantity for '+entry.name);
        for(let i=1;i<=Math.min(12,24-total(items)+entry.quantity);i++) quantity.add(new Option(String(i),String(i),false,i===entry.quantity));
        quantity.onchange=()=>{entry.quantity=Number(quantity.value);update(items);render();};
        const remove=document.createElement('button');remove.type='button';remove.textContent='Remove';
        remove.setAttribute('aria-label','Remove '+entry.name);
        remove.onclick=()=>{items=update(items.filter(x=>x!==entry));render();};
        line.append(name,quantity,remove);area.append(line);
    }
    $('cartStatus').textContent=items.length?`${total(items)} ${total(items)===1?'item':'items'} selected`:'';
    button.disabled=!ready||sending||!items.length;
    for(const c of area.querySelectorAll('select,button')) c.disabled=sending;
}
async function initialize(){
    render();
    try{
        const res=await fetch('/api/pickup/settings');const cfg=await res.json();
        if(!res.ok||!cfg.enabled||!cfg.siteKey) throw new Error();
        if(!window.turnstile)await new Promise((resolve,reject)=>{
            const s=document.createElement('script');s.src='https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit';s.onload=resolve;s.onerror=reject;document.head.append(s);
        });
        checkId=window.turnstile.render('#pickupCheck',{sitekey:cfg.siteKey,action:'pickup',callback:t=>checked=t,'expired-callback':()=>checked='','error-callback':()=>{checked='';status.textContent='Security check unavailable. Please refresh or call '+phone+'.';}});
        ready=true;status.textContent='';
    }catch{status.textContent='Online pickup requests aren’t enabled yet. Please call '+phone+' to ask about pickup.';}
    render();
}
form.onsubmit=async e=>{
    e.preventDefault();
    if(!ready||sending||!items.length)return;
    if(!checked){status.textContent='Complete the security check and try again.';return;}
    const fields=new FormData(form);
    const data={name:fields.get('name'),phone:fields.get('phone'),email:fields.get('email'),adult:fields.get('adult')==='on',items};
    const next=JSON.stringify(data);
    if(next!==requestFingerprint||!requestKey){requestFingerprint=next;requestKey=crypto.randomUUID();}
    sending=true;render();status.textContent='Sending your pickup request…';
    try{
        const res=await fetch('/api/pickup',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({...data,requestId:requestKey,token:checked})});
        const result=await res.json();
        if(!res.ok||!result.ok){status.textContent=result.error||'Your request couldn’t be sent. Please call '+phone+'.';return;}
        form.reset();items=update([]);requestKey=null;requestFingerprint='';
        status.textContent='Request '+result.reference+' received. Please wait for confirmation at the email address or phone number you provided before coming to the store. Bring a valid government-issued photo ID showing you’re 21 or older.';
    }catch{status.textContent='We couldn’t confirm receipt. Retry once or call '+phone+'.';}
    finally{sending=false;checked='';if(checkId!==null)window.turnstile.reset(checkId);render();}
};
window.addEventListener('pageshow',()=>{if(!sending){items=cart();render();}});
initialize();
