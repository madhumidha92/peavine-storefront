const collator = new Intl.Collator('en', { sensitivity: 'base', numeric: true });

export function normalize(value) {
    return String(value ?? '').toLocaleLowerCase('en-US').normalize('NFKD')
        .replace(/\p{M}/gu, '').replace(/['’]/g, '').replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
}

const aliases = [
    [/whisk|bourbon|scotch/, 'whisky whiskey'],
    [/ready.to.drink|premix|cocktail/, 'rtd ready to drink premix premixed canned cocktail'],
    [/non.alcohol|alcohol.free/, 'zero proof na alcohol free'],
    [/ipa|india pale ale/, 'ipa india pale ale'],
    [/cognac|brandy/, 'brandy'],
    [/craft beer/, 'brewery craftbeer']
];

export function indexProducts(items) {
    return items.map(item => {
        const details = normalize([item.category,item.style].join(' '));
        const terms = aliases.filter(([pattern]) => pattern.test(details)).map(([,value]) => value).join(' ');
        return {item, key: ' ' + normalize([item.name, details, item.description, item.size, item.aliases, item.gtin, terms].join(' '))};
    });
}

export function filterProducts(index, query = '', department = '', sort = 'category') {
    const tokens = normalize(query).replace(/\b(near me|north reno|reno nv|reno)\b/g,' ').split(' ').filter(Boolean);
    return index.filter(({item,key}) => (!department || item.category === department)
        && tokens.every(token => key.includes(' ' + token)))
        .map(({item}) => item)
        .sort((a,b) => sort === 'za' ? collator.compare(b.name,a.name)
            : sort === 'az' ? collator.compare(a.name,b.name)
            : collator.compare(a.category,b.category) || collator.compare(a.name,b.name));
}
