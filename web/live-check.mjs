// Exercise the real, anonymous public entry point. No cookies, payments or messages.
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';

const origin = process.env.PUBLIC_ORIGIN || 'http://localhost:3000';
const local = new URL(origin);
assert(['localhost','127.0.0.1'].includes(local.hostname));
const read = name => JSON.parse(readFileSync(new URL('../src/main/resources/static/' + name, import.meta.url)));
const get = async path => {
    const res = await fetch(origin + path, {redirect:'error', signal:AbortSignal.timeout(10000)});
    assert.equal(res.status,200,path);
    return res;
};

const xml = await (await get('/sitemap.xml')).text();
const paths = new Set([...xml.matchAll(/<loc>(.*?)<\/loc>/g)].map(match => {
    const url = new URL(match[1]);
    assert.equal(url.origin,origin);
    return url.pathname;
}));
assert.equal(paths.size,360);
assert.equal([...paths].filter(path => path.startsWith('/departments/')).length,15);
for (const product of read('catalog.json')) assert(paths.has('/products/' + product.slug));
const manifest = read('catalog-photos.json');
const photoByPath = new Map(read('catalog.json').map(p=>['/products/'+p.slug,manifest[p.name]]));
for (const path of paths) {
    const page = await (await get(path)).text();
    assert(page.includes('rel="canonical" href="' + origin + path + '"'),path);
    assert(page.includes('Are you 21 or older?') && page.includes('inert aria-hidden'),path);
    if (path.startsWith('/products/')) {
        const data = JSON.parse(page.match(/application\/ld\+json">(.+?)<\/script>/)[1]);
        assert.equal(data.url,origin + path);
        assert.equal(data['@type'],'Product');
        assert(!data.offers);
        const photo = photoByPath.get(path);
        assert.equal(data.image,photo ? origin+'/photos/'+photo.file : undefined,path);
        if (photo) {
            assert(page.includes(photo.source.replaceAll('&','&amp;')),path);
            assert(page.includes(photo.license),path);
        }
    }
}
const photos = Object.values(read('catalog-photos.json'));
for (const photo of photos) {
    const res = await get('/photos/' + photo.file);
    assert.equal(res.headers.get('content-type'),'image/webp');
    assert((await res.arrayBuffer()).byteLength > 0);
}
console.log('Live checks passed for', paths.size, 'pages and', photos.length, 'photos');
