export function renderer(assets){
const products=JSON.parse(assets['/catalog.json']), pictures=JSON.parse(assets['/catalog-photos.json']);
const esc=v=>String(v).replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;');
const shelf=c=>'/departments/'+c.toLowerCase().replace(/[^a-z0-9]+/g,'-');
const groups=[...new Set(products.map(p=>p.category))].sort();
const productPath=p=>'/products/'+p.slug;
const byPath=new Map(products.map(p=>[productPath(p),p]));
const shelves='<nav class="shelves" aria-label="Browse departments">'+groups.map(c=>`<a href="${shelf(c)}">${esc(c)}</a>`).join('')+'</nav>';
const directory=list=>'<div class="directory">'+list.map(p=>`<a href="${productPath(p)}">${esc(p.name)}<small>${esc(p.style)}</small></a>`).join('')+'</div>';
const storeInfo={'@context':'https://schema.org','@type':'LiquorStore',name:'Peavine Fine Wine & Spirits',telephone:'+17753579631',address:{'@type':'PostalAddress',streetAddress:'4794 N Virginia St',addressLocality:'Reno',addressRegion:'NV',postalCode:'89506',addressCountry:'US'}};
function discover(url){
 const path=url.pathname,origin=url.origin;
 const send=(body,mime='text/html')=>({body,mime});
 if(path==='/robots.txt')return send('User-agent: *\nAllow: /\nDisallow: /api/\nSitemap: '+origin+'/sitemap.xml\n','text/plain');
 if(path==='/sitemap.xml')return send('<?xml version="1.0" encoding="UTF-8"?><urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">'+['/','/catalog.html',...groups.map(shelf),...byPath.keys()].map(x=>'<url><loc>'+esc(origin+x)+'</loc></url>').join('')+'</urlset>','application/xml');
 const head=data=>`<link rel="canonical" href="${esc(origin+path)}"><script type="application/ld+json">${JSON.stringify(data).replaceAll('<','\\u003c')}</script></head>`;
 if(path==='/')return send(assets['/'].replace('</head>',()=>head({...storeInfo,url:origin+'/'})));
 const template=assets['/catalog.html'];
 if(path==='/catalog.html')return send(template.replace('<!--departments-->',shelves).replace('</head>',()=>head({'@context':'https://schema.org','@type':'CollectionPage',name:'North Reno drinks catalog'})));
 const p=byPath.get(path),c=p?.category||groups.find(x=>shelf(x)===path);
 if(!c)return null;
 const list=products.filter(x=>x.category===c&&x!==p).sort((a,b)=>a.name.localeCompare(b.name));
 const title=(p?.name||c)+' in North Reno | Peavine Fine Wine & Spirits';
 const description=(p?p.description:'Explore '+c+' at Peavine Fine Wine & Spirits.')+' Call (775) 357-9631 for price and availability at 4794 N Virginia St, Reno, NV.';
 const photo=p&&pictures[p.name];
 const data=p?{'@context':'https://schema.org','@type':'Product',name:p.name,description:p.description,category:c,url:origin+path,image:photo?origin+'/photos/'+photo.file:undefined,gtin:p.gtin||undefined}:{'@context':'https://schema.org','@type':'ItemList',name:c,itemListElement:list.map((x,i)=>({'@type':'ListItem',position:i+1,url:origin+productPath(x)}))};
 const crumb=`<div class="crumbs"><a href="/">Home</a> / <a href="/catalog.html">Catalog</a> / <a href="${shelf(c)}">${esc(c)}</a></div>`;
 const visual=photo?`<figure><img src="/photos/${esc(photo.file)}" alt="${esc(p.name)}"><figcaption><a href="${esc(photo.source)}">${esc(photo.credit)}</a> · <a href="${esc(photo.license)}">License</a></figcaption></figure>`:'';
 const main=p?`<article class="detail"${photo?'':' style="grid-template-columns:1fr;max-width:800px"'}>${visual}<div><div class="style">${esc(p.style)}</div><h1>${esc(p.name)}</h1><p>${esc(p.description)} ${esc(p.size||'')}</p>
 <p><strong>Peavine Fine Wine &amp; Spirits · North Reno</strong><br>4794 N Virginia St, Reno, NV 89506</p>
 <p>Call <a href="tel:+17753579631">(775) 357-9631</a> for price and availability.</p>
 <div class="actions"><button class="button navy" data-add="${esc(p.name)}">Add to pickup list</button><a href="/pickup.html">View pickup list</a></div>
 <div id="feedback" role="status"></div><p>Wait for confirmation before visiting. Bring a valid ID showing you’re 21 or older.</p>
 <a href="https://www.google.com/maps/dir/?api=1&amp;destination=4794+N+Virginia+St+Reno+NV+89506">Get directions</a></div></article>
 <h2>More in ${esc(c)}</h2>${directory(list.slice(0,6))}`:
 `<h1 class="shelfTitle">${esc(c)}</h1><p>North Reno · <a href="tel:+17753579631">Call for prices and availability</a></p><a href="/catalog.html?category=${encodeURIComponent(c)}">Search this department</a>${directory(list)}${shelves}`;
 return send(template.replace(/<title>.*?<\/title>/,()=>'<title>'+esc(title)+'</title>').replace(/name="description" content="[^"]*"/,()=>`name="description" content="${esc(description)}"`).replace('/catalog.js?v=7','/product.js').replace('</head>',()=>head(data)).replace(/<main[\s\S]*?<\/main>/,()=>`<main id="main" class="wrap">${crumb}${main}</main>`));
}
return discover; }
