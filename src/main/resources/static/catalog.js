import {add,total} from '/pickup-store.mjs?v=6';
import {indexProducts, filterProducts} from '/catalog-search.mjs';

const byId = id => document.getElementById(id);
const form = byId('filters'), input = byId('search'), category = byId('category'),
    sort = byId('sort'), results = byId('results'), count = byId('count'), more = byId('showMore');
const LIMIT = 24;
const departments = {
    'Whiskey':'#81532c','Wine':'#78394f','Beer':'#3b554d','Craft Beer':'#457463',
    'Ready-to-Drink':'#9a5542','Premixed Cocktails':'#8a4d57','Hard Cider & Sake':'#7f6d39','Nonalcoholic':'#52636c','Tequila & Mezcal':'#6a6f3e','Gin':'#4a6477','Vodka':'#427287',
    'Rum':'#aa593c','Brandy & Cognac':'#7d4935','Liqueurs & Aperitifs':'#9c4b55','Mixers & Bar':'#596044'
};
let indexed = [], visible = LIMIT, loaded = false;
let photos = {};
function renderCartLabel(){
    const n=total();
    byId('cartLink').textContent=n?`View pickup list (${n})`:'View pickup list';
}
renderCartLabel();
window.addEventListener('pageshow',renderCartLabel);
const S = 'http://www.w3.org/2000/svg';
const glass = {
    wine: 'M11 4h10l2 7a7 7 0 0 1-14 0l2-7Zm5 14v8m-6 0h12M10 11h12',
    spirit: 'M13 3h6v7l4 4v13H9V14l4-4V3Zm0 4h6M9 19h14m-10 4h6',
    beer: 'M9 10h13v17H9zM22 12h3c4 0 4 8 0 8h-3M12 15v8m7-8v8M9 10c-2-2 0-5 3-5 1-3 6-3 7 0 3-1 5 2 3 5',
    can: 'M12 4h8l2 3v18l-2 3h-8l-2-3V7l2-3Zm-2 5h12m-12 14h12m-8-5 4-4',
    mixer: 'M13 3h6v5l2 3v16H11V11l2-3V3Zm-2 12h10m-8 5h6'
};
function iconType(cat) {
    if (cat === 'Wine' || cat === 'Hard Cider & Sake') return 'wine';
    if (cat === 'Beer' || cat === 'Craft Beer') return 'beer';
    if (cat === 'Ready-to-Drink' || cat === 'Premixed Cocktails') return 'can';
    if (cat === 'Mixers & Bar' || cat === 'Nonalcoholic') return 'mixer';
    return 'spirit';
}
function productThumb(p, photo) {
    const thumb = document.createElement('div'); thumb.className = 'productThumb';
    const svg = document.createElementNS(S,'svg'), path = document.createElementNS(S,'path');
    for (const [k,v] of Object.entries({viewBox:'0 0 32 32',fill:'none',stroke:'currentColor','stroke-width':'1.4','stroke-linecap':'round','stroke-linejoin':'round','aria-hidden':'true'})) svg.setAttribute(k,v);
    path.setAttribute('d',glass[iconType(p.category)]); svg.append(path);
    const placeholder = renderText('span','No photo');
    thumb.append(svg,placeholder);
    if (photo && /^[a-z0-9-]+\.webp$/.test(photo.file)) {
        const img = document.createElement('img');
        img.loading = 'lazy'; img.decoding = 'async'; img.width = 64; img.height = 74;
        img.alt = ''; img.addEventListener('load', () => { placeholder.hidden = true; });
        img.addEventListener('error',() => { img.remove(); });
        img.src = '/photos/' + photo.file;
        thumb.append(img);
    }
    return thumb;
}
function creditLine(photo) {
    if (!(photo?.source?.startsWith('https://') && photo?.license?.startsWith('https://'))) return null;
    const row = renderText('p','Photo: ','photoCredit');
    const credit = renderText('a',photo.credit || 'Source'); credit.href = photo.source;
    const license = renderText('a','license'); license.href = photo.license;
    row.append(credit, ' · ', license); if (!/resiz/i.test(photo.credit || '')) row.append(' · resized');
    return row;
}

const renderText = (tag, value, klass) => {
    const el = document.createElement(tag); el.textContent = value;
    if (klass) el.className = klass;
    return el;
};
function makeCard(p) {
    const card = document.createElement('article');
    card.className = 'productCard';
    card.style.setProperty('--tone', departments[p.category] || '#7d697d');
    const photo = Object.hasOwn(photos,p.name) ? photos[p.name] : null;
    const top = document.createElement('div'); top.className = 'productTop';
    const labels = document.createElement('div');
    labels.append(renderText('p',[p.category,p.style].filter(Boolean).join(' · '),'type'),renderText('h3',p.name));
    const link = renderText('a',p.name);
    link.href='/products/'+p.slug;
    labels.querySelector('h3').replaceChildren(link);
    top.append(productThumb(p,photo),labels); card.append(top,renderText('p',p.description,'desc'));
    if (p.size) card.append(renderText('p',p.size,'size'));
    const credit = creditLine(photo); if (credit) card.append(credit);
    const pickup = renderText('button','Add to pickup list','pickupAdd');
    pickup.type='button';pickup.setAttribute('aria-label','Add '+p.name+' to pickup list');
    pickup.addEventListener('click',()=>{
        byId('catalogCartStatus').textContent=add(p.name)?p.name+' added.':'Pickup list limit reached. Review or remove items.';
        renderCartLabel();
    });
    card.append(pickup);
    return card;
}
function updateUrl() {
    const url = new URL(location.href);
    for (const [key,val] of [['q',input.value.trim()],['category',category.value],['sort',sort.value === 'category' ? '' : sort.value]]) {
        if (val) url.searchParams.set(key,val); else url.searchParams.delete(key);
    }
    history.replaceState(null,'',url);
}
function render(append = false) {
    if (!loaded) return;
    const matches = filterProducts(indexed,input.value,category.value,sort.value);
    const current = Math.min(visible,matches.length);
    if (!append) results.replaceChildren();
    if (matches.length) {
        const start = append ? Math.max(0,visible - LIMIT) : 0;
        const fragment = document.createDocumentFragment();
        matches.slice(start,current).forEach(p => fragment.append(makeCard(p)));
        results.append(fragment);
        if (append) {
            const firstNew = results.children[start]?.querySelector('h3');
            if (firstNew) { firstNew.tabIndex = -1; firstNew.focus(); }
        }
    } else {
        results.append(renderText('p','No matches. Try a shorter search or a different department.','largeEmpty'));
    }
    count.textContent = matches.length ? `Showing ${current} of ${matches.length} ${matches.length === 1 ? 'product' : 'products'}` : '0 matches';
    more.hidden = matches.length <= visible;
    updateUrl();
}
const filterChanged = () => { visible = LIMIT; render(); };
form.addEventListener('submit',event => {event.preventDefault(); filterChanged();});
input.addEventListener('input',filterChanged);
category.addEventListener('change',filterChanged);
sort.addEventListener('change',filterChanged);
byId('clearFilters').addEventListener('click',() => {form.reset(); filterChanged(); input.focus();});
more.addEventListener('click',() => {visible += LIMIT; render(true);});
for (const button of document.querySelectorAll('[data-catalog-query],[data-catalog-department]')) {
    button.addEventListener('click',() => {
        input.value = button.dataset.catalogQuery || '';
        category.value = button.dataset.catalogDepartment || '';
        sort.value = 'category';
        filterChanged();
        input.focus();
    });
}

try {
    const [res, imageMap] = await Promise.all([
        fetch('/catalog.json'),
        fetch('/catalog-photos.json?v=4').then(r => r.ok ? r.json() : {}).catch(() => ({}))
    ]);
    photos = imageMap && typeof imageMap === 'object' ? imageMap : {};
    if (!res.ok) throw new Error('Catalog unavailable');
    const data = await res.json();
    if (!Array.isArray(data) || !data.length) throw new Error('Catalog empty');
    indexed = indexProducts(data);
    [...new Set(data.map(p => p.category))].sort().forEach(p => category.add(new Option(p,p)));
    const args = new URLSearchParams(location.search);
    input.value = (args.get('q') || '').slice(0,100);
    if ([...category.options].some(o => o.value === args.get('category'))) category.value = args.get('category');
    if (['az','za'].includes(args.get('sort'))) sort.value = args.get('sort');
    loaded = true; render();
} catch {
    count.textContent = 'Catalog unavailable';
    results.replaceChildren(renderText('p','Please refresh, or call the store at (775) 357-9631.','largeEmpty'));
}
