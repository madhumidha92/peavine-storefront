import {NextRequest,NextResponse} from 'next/server';

export function proxy(request:NextRequest) {
    const nonce = Buffer.from(crypto.randomUUID()).toString('base64');
    const policy = "default-src 'self'; script-src 'self' 'nonce-"+nonce+"' 'strict-dynamic'; "+
        "style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; "+
        "object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'";
    const headers = new Headers(request.headers);
    headers.set('Content-Security-Policy',policy);
    const out = NextResponse.next({request:{headers}});
    out.headers.set('Content-Security-Policy',policy);
    out.headers.set('Cache-Control','private, no-store');
    out.headers.set('X-Robots-Tag','noindex, nofollow');
    out.headers.set('X-Frame-Options','DENY');
    out.headers.set('X-Content-Type-Options','nosniff');
    out.headers.set('Referrer-Policy','no-referrer');
    out.headers.set('Permissions-Policy','camera=(), microphone=(), geolocation=()');
    return out;
}
export const config = {matcher:['/admin/:path*']};
