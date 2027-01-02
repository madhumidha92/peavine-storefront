import {NextRequest} from 'next/server';
import {readBody} from '../../../../upstream.mjs';

export const dynamic='force-dynamic';
const reads = new Set(['csrf','me']);
const writes = new Set(['login','logout','overview','detail','products','users','change','edit','audit']);

async function dispatch(req:NextRequest,context:{params:Promise<{action:string}>}) {
    const {action}=await context.params;
    const origin=process.env.PUBLIC_ORIGIN || 'http://localhost:3000';
    const id=crypto.randomUUID().replaceAll('-','');
    const headers=new Headers({'Cache-Control':'private, no-store','X-Request-ID':id,
        'Content-Type':'application/json','X-Robots-Tag':'noindex, nofollow'});
    const reject=(status:number)=>new Response('{"error":"Request unavailable."}',{headers,status});
    const write=req.method==='POST';
    if (req.nextUrl.search || !(write?writes:reads).has(action)) return reject(404);
    if (write && (req.headers.get('origin')!==origin ||
        req.headers.get('content-type')?.split(';')[0]!=='application/json')) return reject(403);
    if (process.env.APP_ENV==='production' && !origin.startsWith('https://')) return reject(503);
    const upstream=new Headers({'X-Request-ID':id,'Accept':'application/json'});
    const cookies=['PV_CSRF','PV_STAFF','PV_EMAIL'].flatMap(name=>{
        const value=req.cookies.get(name)?.value;
        return value && /^[a-zA-Z0-9_-]{1,128}$/.test(value)?[name+'='+value]:[];
    });
    upstream.set('Cookie',cookies.join('; '));
    try {
        let body;
        if (write) {
            upstream.set('Origin',origin);
            upstream.set('Content-Type','application/json');
            upstream.set('X-XSRF-TOKEN',req.headers.get('X-XSRF-TOKEN') || '');
            body=await readBody(req,12000);
            if (body===null) return reject(413);
        }
        const res=await fetch((process.env.API_URL || 'http://127.0.0.1:8080')+'/admin/api/'+action,
            {method:req.method,body,headers:upstream,cache:'no-store',redirect:'error',signal:AbortSignal.timeout(12000)});
        if (res.status===429 && res.headers.get('Retry-After')==='60') headers.set('Retry-After','60');
        if (!res.ok) return reject(res.status);
        for (const cookie of res.headers.getSetCookie()) {
            if (/^PV_(STAFF|CSRF|EMAIL)=/.test(cookie) && /; HttpOnly/i.test(cookie) &&
                (process.env.APP_ENV!=='production' || /; Secure/i.test(cookie))) headers.append('Set-Cookie',cookie);
        }
        return new Response(res.status===204?null:JSON.stringify(await res.json()),{status:res.status,headers});
    } catch { return reject(503); }
}
export {dispatch as GET,dispatch as POST};
