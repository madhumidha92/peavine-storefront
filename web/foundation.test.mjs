import {test} from 'node:test';
import assert from 'node:assert/strict';
import {GET, POST} from './app/[[...path]]/route.js';
import {issue, age} from './age.mjs';

const origin = process.env.PUBLIC_ORIGIN = 'https://store.example';
const cookie = issue('yes').split(';')[0];
const get = (path, token=cookie) => GET(new Request(origin + path, {headers:{cookie:token}}));
const post = (body, source=origin, session=cookie) => POST(new Request(origin + '/api/contact', {
    method:'POST', headers:{origin:source,cookie:session,'content-type':'application/json'},body
}));

test('signed cookie expiration and tampering', () => {
    const now = Date.now;
    const request = token => new Request(origin,{headers:{cookie:token}});
    assert.match(issue('yes',true), /HttpOnly; SameSite=Lax; Secure; Max-Age=2592000/);
    assert.doesNotMatch(issue('yes'), /Max-Age/);
    assert.equal(age(request(cookie)).state,'yes');
    assert.equal(age(request(cookie+'x')).state,undefined);
    try {
        Date.now = () => now() + 86401000;
        assert.equal(age(request(cookie)).state,undefined);
    } finally { Date.now = now; }
});

test('age gate rejects missing cookies, denial and foreign POSTs', async () => {
    const submit = (token, source) => POST(new Request(origin + '/pickup.html', {
        method:'POST', headers:{cookie:token,origin:source},body:new URLSearchParams({age:'yes'})
    }));
    assert.equal((await submit('',origin)).status,403);
    assert.equal((await submit(issue('no'),origin)).status,403);
    assert.equal((await submit(cookie,'https://other.example')).status,403);
    assert.equal((await get('/catalog.json','')).status,403);
    assert.equal((await get('/catalog.html',issue('no'))).status,403);
});

test('backend failure leaves homepage, robots and assets available and retries reads only',async t=>{
    let calls=0;
    t.mock.method(globalThis,'fetch',async () => { calls++; throw Error('offline'); });
    for (const path of ['/','/site.css','/logo.jpg','/hero.webp','/guide.mjs','/robots.txt','/age.js']) {
        assert.equal((await get(path)).status,200);
    }
    assert.equal(calls,0);
    assert.equal((await get('/products/hoegaarden-belgian-white')).status,503);
    assert.equal(calls,2);
    assert.equal((await post('{}')).status,503);
    assert.equal(calls,3);
});

test('proxy rejects cross-origin, oversized and excessive requests before forwarding',async t=>{
    const fresh = issue('yes').split(';')[0];
    let calls=0;
    t.mock.method(globalThis,'fetch',async () => {calls++; return Response.json({ok:true});});
    assert.equal((await post('{}','https://other.example')).status,403);
    assert.equal((await post('x'.repeat(12001))).status,413);
    assert.equal(calls,0);
    for(let i=0;i<10;i++) assert.equal((await post('{}',origin,fresh)).status,200);
    const res = await post('{}',origin,fresh);
    assert.equal(res.status,429);
    assert.match(res.headers.get('x-request-id'),/^[a-f0-9]{32}$/);
    assert.equal(calls,10);
});

test('production health fails closed without HTTPS and a signing secret', async () => {
    const old = {...process.env};
    try {
        process.env.APP_ENV = 'production';
        delete process.env.AGE_COOKIE_SECRET;
        assert.equal((await get('/health/live')).status,503);
        process.env.AGE_COOKIE_SECRET = crypto.randomUUID();
        process.env.PUBLIC_ORIGIN = 'http://store.example';
        assert.equal((await get('/health/live')).status,503);
        process.env.PUBLIC_ORIGIN = origin;
        assert.equal((await get('/health/live')).status,200);
    } finally {
        for (const name of ['APP_ENV','PUBLIC_ORIGIN','AGE_COOKIE_SECRET']) {
            if (old[name] === undefined) delete process.env[name];
            else process.env[name] = old[name];
        }
    }
});

test('denial from another open tab supersedes previous admission', async () => {
    const result = await POST(new Request(origin + '/', {
        method:'POST', headers:{origin,cookie}, body:new URLSearchParams({age:'no'})
    }));
    assert.equal(result.status,303);
    const denial = result.headers.get('set-cookie').split(';')[0];
    const page = await get('/products/hoegaarden-belgian-white', denial);
    assert.equal(page.status,403);
    assert.doesNotMatch(await page.text(),/Hoegaarden/);
});
