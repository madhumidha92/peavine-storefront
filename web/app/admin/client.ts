export type Store = {id:string;store_code:string;name:string;role:'OWNER'|'MANAGER'|'EMPLOYEE'};
export type User = {name:string;id:string;emailVerified:boolean;stores:Store[]};
export type Stats = Record<'total'|'active'|'hidden'|'variants'|'brands'|'categories'|'photographed'|
    'missing'|'verified'|'priced'|'reference'|'review',number> & {departments:string[];labels:string[]};

export class EditConflict extends Error {}

let token:Promise<string>|undefined;
export async function call<T>(action:string,body?:unknown):Promise<T> {
    const headers:Record<string,string>={};
    if (body) {
        token??=call<{csrf:string}>('csrf').then(r=>r.csrf);
        headers['X-XSRF-TOKEN']=await token;
        headers['Content-Type']='application/json';
    }
    const res=await fetch('/admin/api/'+action,{headers,method:body?'POST':'GET',
        cache:'no-store',body:body?JSON.stringify(body):undefined});
    if (!res.ok) {
        token=undefined;
        if (res.status===401 && action!=='login') location.replace('/admin/login');
        if (action==='login' && res.status===429 && res.headers.get('Retry-After')==='60')
            throw new Error('A code was sent recently. Wait one minute before requesting another.');
        if (action==='login' && res.status===502)
            throw new Error('We couldn’t send the email. Ask an owner to check email delivery or use a saved recovery code.');
        if (action==='edit' && res.status===409)
            throw new EditConflict('The product or its listings changed. Review the latest details before saving again.');
        if (action==='edit' && res.status===400)
            throw new Error('Check the listing and use plain text without angle brackets or line breaks.');
        throw new Error(res.status===429?'Too many attempts. Wait 10 minutes before trying again.':
            res.status===409?'Keep at least one other active, enrolled owner for this store.':
            res.status>=500?'Service unavailable. Please try again later.':
            action==='login'?'Unable to sign in. Check your credentials and use a fresh code.':
            res.status===403?'Access denied. Check your permissions and current password.':
            'Request not accepted. Check the details and try again.');
    }
    return res.status===204?undefined as T:res.json();
}
export const message=(e:unknown)=>e instanceof Error?e.message:'Unable to load this view.';
export const time=(date:string|null)=>date?new Date(date).toLocaleString():'Never';
