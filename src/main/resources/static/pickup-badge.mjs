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
