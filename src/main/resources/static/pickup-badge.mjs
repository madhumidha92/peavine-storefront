import {total} from '/pickup-store.mjs?v=6';

function refreshCartBadge() {
    const count = total();
    for (const link of document.querySelectorAll('[data-header-cart]')) {
        link.querySelector('[data-cart-count]').textContent = String(count);
        link.setAttribute('aria-label', `Pickup cart, ${count} ${count === 1 ? 'item' : 'items'}`);
    }
}
window.addEventListener('peavine-cart-change',refreshCartBadge);
window.addEventListener('pageshow',refreshCartBadge);
refreshCartBadge();

// Wider fallback fonts can push the cart off screen even at the same viewport width.
const header = document.querySelector('.siteHeader .head');
function fitHeader() {
    if (!header) return;
    header.classList.remove('compact');
    if (header.getBoundingClientRect().left + header.scrollWidth > document.documentElement.clientWidth - 4) {
        header.classList.add('compact');
    }
}
window.addEventListener('resize', fitHeader);
window.addEventListener('peavine-cart-change', fitHeader);
document.fonts.ready.then(fitHeader);
fitHeader();
