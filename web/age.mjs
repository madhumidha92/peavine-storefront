import {createHmac, randomBytes, timingSafeEqual} from 'node:crypto';

const temporaryKey = randomBytes(32);
const name = 'peavine_age';

function config() {
    const origin = new URL(process.env.PUBLIC_ORIGIN || 'http://localhost:3000');
    const secure = origin.protocol === 'https:';
    const secret = process.env.AGE_COOKIE_SECRET;
    const days = Number(process.env.AGE_REMEMBER_DAYS || 30);
    if (!['local','test','production'].includes(process.env.APP_ENV || 'local') ||
        (process.env.PUBLIC_ORIGIN && process.env.PUBLIC_ORIGIN !== origin.origin) ||
        (process.env.APP_ENV === 'production' && (!secure || !secret)) ||
        (secret && secret.length < 32) || !Number.isInteger(days) || days < 1 || days > 30) {
        throw Error('Invalid age gate configuration');
    }
    return {origin, secure, days, secret: secret || temporaryKey};
}

export function checkConfig() {
    config();
}

function sign(data) {
    const {origin, secret} = config();
    return createHmac('sha256', secret).update(origin.origin + '|' + data).digest('base64url');
}

export function issue(state, remember = false) {
    const {secure, days} = config();
    const persistent = state === 'yes' && remember;
    const seconds = persistent ? days * 86400 : state === 'yes' ? 86400 : 0;
    const data = [state, seconds ? Date.now() + seconds * 1000 : 0, randomBytes(16).toString('hex')].join('.');
    return name + '=' + data + '.' + sign(data) + '; Path=/; HttpOnly; SameSite=Lax' +
        (secure ? '; Secure' : '') + (persistent ? '; Max-Age=' + seconds : '');
}

export function age(req) {
    const raw = req.headers.get('cookie')?.split(/;\s*/).find(x => x.startsWith(name + '='))?.slice(name.length + 1);
    if (!raw) return {};
    const [state, expires, id, mac, ...rest] = raw.split('.');
    if (rest.length || !mac || !/^[\w-]{43}$/.test(mac)) return {};
    const expected = sign([state, expires, id].join('.'));
    if (!timingSafeEqual(Buffer.from(mac), Buffer.from(expected))) return {};
    if (expires !== '0' && Number(expires) <= Date.now()) return {};
    return {state, id};
}

export function gate(html, home) {
    const {days} = config();
    // Keep product text and metadata in the response. Only load interaction scripts after admission.
    return html.replace(/<script [^>]*src="[^"]+"[^>]*><\/script>/g, '')
        .replace('</head>', '<link rel="stylesheet" href="/age.css"><script defer src="/age.js"></script></head>')
        .replace('<body>', '<body class="locked"><div inert aria-hidden="true"' + (home ? '' : ' hidden') + '>')
        .replace('</body>', () => `</div>
        <div class="veil"><section class="gate" role="dialog" aria-modal="true" aria-labelledby="age-title" aria-describedby="age-detail">
        <img src="/logo.jpg" alt="Peavine Fine Wine &amp; Spirits" width="76" height="76">
        <h2 id="age-title">Are you 21 or older?</h2>
        <p id="age-detail">You must be 21 years of age or older to enter Peavine Fine Wine &amp; Spirits.</p>
        <form method="post">
          <button autofocus name="age" value="yes">Yes, I am 21 or older</button>
          <button name="age" value="no">No, I am under 21</button>
          <label><input type="checkbox" name="remember"> Remember me for ${days} days</label>
        </form>
        <small>Please enjoy responsibly.</small></section></div></body>`);
}

export function blocked(cookiesDisabled = false) {
    const title = cookiesDisabled ? 'Cookies are required' : 'Access restricted';
    const text = cookiesDisabled ? 'Enable first-party cookies and reload this page to verify your age.' :
        'Thank you for your honesty. This site is only available to visitors aged 21 or older.';
    return `<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>${title}</title><link rel="stylesheet" href="/age.css"><body class="locked">
        <main class="veil"><div class="gate"><img src="/logo.jpg" alt="Peavine" width="76" height="76">
        <h1>${title}</h1><p>${text}</p><small>Please enjoy responsibly.</small></div></main></body></html>`;
}
