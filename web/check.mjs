import {issue} from './age.mjs';
import {GET} from './app/[[...path]]/route.js';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
const dir=new URL('../src/main/resources/static/',import.meta.url);
const read=name=>readFileSync(new URL(name,dir),'utf8');
process.env.PUBLIC_ORIGIN='https://peavine.example';
global.fetch=async url=>new Response(read(new URL(url).pathname.slice(1)));
const cookie=issue('yes').split(';')[0];
const get=async path=>GET(new Request('http://localhost:3000'+path,{headers:{cookie}}));
const body=async path=>{const res=await get(path);assert.equal(res.status,200);return res.text()};
assert.equal((await body('/')).split('<body>')[1],read('index.html').split('<body>')[1]);
const xml=await body('/sitemap.xml');
const links=new Set();
assert.equal([...xml.matchAll(/<loc>/g)].length,360);
for(const [,dept] of (await body('/catalog.html')).matchAll(/href="(\/departments\/[^"]+)"/g)){
 assert(xml.includes('https://peavine.example'+dept));
 for(const [,path] of (await body(dept)).matchAll(/href="(\/products\/[^"]+)"/g))links.add(path);
}
assert.equal(links.size,343);
for(const path of links){
 const page=await body(path);
 const canonical='https://peavine.example'+path;
 assert(xml.includes(canonical));
 assert(page.includes('rel="canonical" href="'+canonical+'"'));
 assert.equal(JSON.parse(page.match(/application\/ld\+json">(.+?)<\/script>/)[1]).url,canonical);
 assert(page.includes('data-add='));
}
assert.equal((await get('/products/missing')).status,404);
assert((await body('/robots.txt')).includes('https://peavine.example/sitemap.xml'));
console.log('Passed',links.size,'product pages');
