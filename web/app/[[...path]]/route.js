import {readFile} from 'node:fs/promises';
import {resolve, basename} from 'node:path';
import {homepage, renderer, robots} from '../../render.mjs';
import {age, issue, blocked, gate, checkConfig} from '../../age.mjs';
import {allow, call, readBody} from '../../upstream.mjs';

export const dynamic = 'force-dynamic';
export const runtime = 'nodejs';

const root = resolve(process.cwd(), basename(process.cwd()) === 'web' ? '..' : '.', 'src/main/resources/static');
const read = name => readFile(/* turbopackIgnore: true */ root + '/' + name);
const types = {css:'text/css', js:'text/javascript', mjs:'text/javascript', webp:'image/webp', jpg:'image/jpeg', json:'application/json'};
const submissions = new Set(['/api/contact','/api/chat','/api/pickup']);
const settings = new Set(['/api/settings','/api/pickup/settings','/api/tobacco-reference']);
const probes = new Set(['/api/health','/api/health/live','/api/health/ready']);
const unavailable = 'Temporarily unavailable. Please try again or call (775) 357-9631.';
const html = 'text/html; charset=utf-8';
const json = 'application/json';
const headers = {
    'Cache-Control':'private, no-store',
    'X-Content-Type-Options':'nosniff',
    'X-Frame-Options':'DENY',
    'Referrer-Policy':'strict-origin',
    'Permissions-Policy':'camera=(), microphone=(), geolocation=()',
    'Content-Security-Policy':"default-src 'self'; img-src 'self' data:; script-src 'self' https://challenges.cloudflare.com; style-src 'self' 'unsafe-inline'; frame-src https://challenges.cloudflare.com; connect-src 'self' https://challenges.cloudflare.com; form-action 'self'; base-uri 'none'; object-src 'none'; frame-ancestors 'none'"
};

let snapshot, pending, expires = 0;
async function refresh(id) {
    const result = await call('/catalog.json', id);
    if (result.status !== 200) throw Error('Unavailable');
    const assets = {
        '/catalog.json':result.text,
        '/catalog.html':String(await read('catalog.html'))
    };
    const render = renderer(assets);
    // Compatibility response only. Rendering uses each product's UUID-linked photo.
    const photos = Object.fromEntries(JSON.parse(result.text).filter(p=>p.photo).map(p=>[p.name,p.photo]));
    snapshot = {render, data:result.text, photos:JSON.stringify(photos)};
    expires = Date.now() + 30000;
}
async function catalog(id) {
    if (Date.now() >= expires) {
        pending ??= refresh(id).finally(() => {pending = null;});
        await pending;
    }
    return snapshot;
}

async function serve(req) {
    const id = crypto.randomUUID().replaceAll('-', '');
    const input = new URL(req.url);
    const path = input.pathname;
    const url = new URL(process.env.PUBLIC_ORIGIN || 'http://localhost:3000');
    url.pathname = path;
    const send = (body, type='text/plain; charset=utf-8', status=200, extra={}) => {
        if (status >= 400 && path !== '/api/tobacco-reference') console.warn(JSON.stringify({event:'request_failed', request_id:id, status}));
        return new Response(req.method === 'HEAD' ? null : body, {
            status, headers:{...headers,'Content-Type':type,'X-Request-ID':id,...extra}
        });
    };
    const error = (status, message=unavailable, extra) =>
        send(JSON.stringify({error:message}), json, status, extra);
    const post = req.method === 'POST';
    const document = ['/', '/catalog.html', '/pickup.html'].includes(path) ||
        /^\/(products|departments|brands)\/[a-z0-9-]+$/.test(path);
    try {
        if (!post && path === '/health/live') {
            checkConfig();
            return send('ok');
        }
        if (!post && path === '/index.html') return send(null, html, 308, {Location:'/'});
        if (!post && /^\/(?:[a-z0-9-]+\.(?:css|m?js)|hero\.webp|logo\.jpg|age\.css)$/.test(path)) {
            const file = await read(path.slice(1)).catch(() => null);
            return file ? send(file, types[path.split('.').pop()]) : send('Not found', undefined, 404);
        }
        if (!post && path === '/robots.txt') {
            return send(robots(url.origin));
        }
        const visitor = age(req);
        if (post && req.headers.get('origin') !== url.origin) return error(403,'Please use the Peavine website.');
        if (post && document) {
            if (visitor.state === 'no') return send(blocked(), html, 403);
            if (!visitor.state) return send(blocked(true), html, 403);
            if (!req.headers.get('content-type')?.startsWith('application/x-www-form-urlencoded')) return error(415);
            const raw = await readBody(req, 256);
            if (!raw) return error(400);
            const form = new URLSearchParams(raw);
            const choice = form.get('age');
            if (!['yes','no'].includes(choice)) return error(400);
            // A stale gate in another tab may still deny access. Repeated approval
            // must not mint fresh rate-limit identities for an admitted session.
            if (visitor.state === 'yes' && choice === 'yes') {
                return send(null,html,303,{Location:path + input.search});
            }
            return send(null, html, 303, {
                'Set-Cookie':issue(choice, form.has('remember')), Location:path + input.search
            });
        }
        if (post && !submissions.has(path)) return error(405);
        if (probes.has(path) || settings.has(path) || submissions.has(path)) {
            if (submissions.has(path) && !post) return error(405);
            if (!probes.has(path) && visitor.state !== 'yes') return error(403);
            let body;
            if (post) {
                if (!allow(visitor.id)) return error(429,'Please wait a minute and try again.',{'Retry-After':'60'});
                if (input.search || req.headers.get('content-type')?.split(';')[0] !== json) return error(415);
                body = await readBody(req, 12000);
                if (body === null) return error(413,'Request too large.');
            }
            const result = await call(path, id, body);
            if (!result.text || result.status >= 500) return error(result.status || 503);
            return send(JSON.stringify(JSON.parse(result.text)), json, result.status);
        }
        if (visitor.state === 'no') return send(blocked(), html, 403);
        if (path === '/sitemap.xml') return send((await catalog(id)).render(url).body,'application/xml; charset=utf-8');
        if (path === '/catalog.json' || path === '/catalog-photos.json') {
            if (visitor.state !== 'yes') return error(403);
            return send(path === '/catalog.json' ? (await catalog(id)).data : (await catalog(id)).photos, json);
        }
        if (/^\/photos\/[a-z0-9-]+\.webp$/.test(path)) {
            const photo = await read(path.slice(1)).catch(() => null);
            return photo ? send(photo, types.webp) : send('Not found',undefined,404);
        }
        if (!document) return send('Not found',undefined,404);
        let content;
        if (path === '/') {
            const home = String(await read('index.html'));
            content = homepage(home, url.origin);
        } else if (path === '/pickup.html') {
            content = String(await read('pickup.html'));
        } else {
            content = (await catalog(id)).render(url)?.body;
        }
        if (!content) return send('Not found',undefined,404);
        if (visitor.state === 'yes') return send(content,html);
        return send(gate(content, path === '/'),html,200,visitor.state ? {} : {'Set-Cookie':issue('probe')});
    } catch {
        if (path.startsWith('/api/') || path.endsWith('.json')) return error(503);
        return send(unavailable,undefined,503,{'Retry-After':'30'});
    }
}

export {serve as GET,serve as HEAD,serve as POST};
