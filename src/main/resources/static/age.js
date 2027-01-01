const controls = document.querySelectorAll('.gate button, .gate input');
const first = controls[0], last = controls[controls.length - 1];
first.focus({preventScroll: true});
document.addEventListener('keydown', event => {
    if (event.key === 'Escape') event.preventDefault();
    if (event.key !== 'Tab') return;
    if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
    }
});
window.addEventListener('pageshow', event => {
    if (event.persisted) location.reload();
});
