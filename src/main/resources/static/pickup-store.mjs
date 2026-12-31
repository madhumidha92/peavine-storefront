const key='peavine-pickup-v1';
let memory=[];
export function cart(){
    try {
        const parsed=JSON.parse(sessionStorage.getItem(key)||'[]');
        return Array.isArray(parsed)?parsed.filter(x=>typeof x?.name==='string'&&Number.isInteger(x.quantity)&&x.quantity>0&&x.quantity<=12).slice(0,12):[];
    } catch { return memory; }
}
export function update(items){
    memory=items;
    try { sessionStorage.setItem(key,JSON.stringify(items)); } catch {}
    window.dispatchEvent(new Event('peavine-cart-change'));
    return items;
}
export function total(items=cart()){return items.reduce((sum,x)=>sum+x.quantity,0);}
export function add(name){
    const items=cart();
    const current=items.find(x=>x.name===name);
    if (total(items)>=24 || current?.quantity>=12 || (!current && items.length>=12)) return false;
    if (current) current.quantity++; else items.push({name,quantity:1});
    update(items); return true;
}
