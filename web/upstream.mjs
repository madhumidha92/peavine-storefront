const api = process.env.API_URL || 'http://127.0.0.1:8080';

// Count signed sessions and aggregate traffic, never client-supplied proxy headers.
let windowEnd = 0, total = 0;
const counts = new Map();
export function allow(id) {
    const now = Date.now();
    if (now >= windowEnd) {
        windowEnd = now + 60000;
        total = 0;
        counts.clear();
    }
    const count = counts.get(id) || 0;
    if (count >= 10 || total >= 120) return false;
    counts.set(id, count + 1);
    total++;
    return true;
}

export async function readBody(req, limit) {
    if (!req.body || Number(req.headers.get('content-length')) > limit) return null;
    const chunks = [];
    let size = 0;
    for await (const chunk of req.body) {
        size += chunk.length;
        if (size > limit) return null;
        chunks.push(chunk);
    }
    return Buffer.concat(chunks).toString('utf8');
}

export async function call(path, requestId, body) {
    const post = body !== undefined;
    const headers = {'X-Request-ID': requestId, Accept:'application/json'};
    if (post) {
        headers['Content-Type'] = 'application/json';
        headers.Origin = process.env.PUBLIC_ORIGIN || 'http://localhost:3000';
    }
    for (let attempt = 0; attempt < 2; attempt++) {
        try {
            const response = await fetch(api + path, {
                method:post ? 'POST' : 'GET', headers, body, cache:'no-store',
                redirect:'error', signal:AbortSignal.timeout(post ? 26000 : 3500)
            });
            if (response.status >= 500 && !post && attempt === 0) {
                await response.body?.cancel();
            } else {
                return {status:response.status, text:await response.text()};
            }
        } catch {
            if (post || attempt) break;
        }
        await new Promise(resolve => setTimeout(resolve, 150));
    }
    return {status:503};
}
