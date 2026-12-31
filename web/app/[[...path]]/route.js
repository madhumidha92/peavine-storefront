import {renderer} from '../../render.mjs';
export const dynamic='force-dynamic';
export const runtime='nodejs';
let discover,expires=0,pending;
const api=process.env.API_URL||'http://localhost:8080';
async function refresh(){
 const assets={};
 await Promise.all(['/catalog.json','/catalog-photos.json','/catalog.html','/'].map(async path=>{
  const res=await fetch(api+(path==='/'?'/index.html':path),{cache:'no-store',signal:AbortSignal.timeout(8000)});
  if(!res.ok)throw Error('Catalog unavailable');
  assets[path]=await res.text();
 }));
 discover=renderer(assets);
 expires=Date.now()+30000;
}
async function serve(req){
 const input=new URL(req.url);
 const path=input.pathname;
 const url=new URL(process.env.PUBLIC_ORIGIN||'http://localhost:3000');
 url.pathname=path;
 if(path==='/index.html')return Response.redirect(new URL('/',url),308);
 if(path==='/'||path==='/catalog.html'||path==='/robots.txt'||path==='/sitemap.xml'||/^\/(products|departments)\//.test(path)){
  if(req.method==='POST')return new Response(null,{status:405});
  if(Date.now()>=expires){
   pending??=refresh().finally(()=>{pending=null});
   try{await pending}catch{return new Response('Catalog temporarily unavailable',{status:503})}
  }
  const page=discover(url);
  if(!page)return new Response('Not found',{status:404});
  return new Response(req.method==='HEAD'?null:page.body,{headers:{
   'Content-Type':page.mime+'; charset=utf-8','Cache-Control':'no-cache',
   'X-Content-Type-Options':'nosniff','Referrer-Policy':'strict-origin-when-cross-origin',
   'Content-Security-Policy':"default-src 'self'; img-src 'self' data:; script-src 'self' https://challenges.cloudflare.com; style-src 'self' 'unsafe-inline'; frame-src https://challenges.cloudflare.com; connect-src 'self' https://challenges.cloudflare.com; form-action 'self'; base-uri 'none'; object-src 'none'; frame-ancestors 'none'"
  }});
 }
 if(req.method==='POST'&&!['/api/contact','/api/pickup','/api/chat'].includes(path))return new Response(null,{status:405});
 const headers=new Headers();
 for(const key of ['origin','content-type','accept'])if(req.headers.has(key))headers.set(key,req.headers.get(key));
 const upstream=await fetch(api+path+input.search,{method:req.method,headers,cache:'no-store',redirect:'manual',...(req.method==='POST'?{body:req.body,duplex:'half'}:{})});
 const out=new Headers(upstream.headers);
 for(const h of ['transfer-encoding','content-length','content-encoding','connection','keep-alive'])out.delete(h);
 return new Response(upstream.body,{status:upstream.status,headers:out});
}
export {serve as GET,serve as HEAD,serve as POST};
