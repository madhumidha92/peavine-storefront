import assert from 'node:assert/strict';
import test from 'node:test';
import {readFile} from 'node:fs/promises';
import {indexProducts, filterProducts, normalize} from './src/main/resources/static/catalog-search.mjs';
const path='./src/main/resources/static/catalog.json';
const products=JSON.parse(await readFile(new URL(path, import.meta.url)));
const index=indexProducts(products);
test('recommended assortment is substantial, distinct, and unpriced',()=>{
 assert.ok(products.length >= 150);
 assert.equal(new Set(products.map(p => normalize(p.name))).size, products.length);
 for (const p of products) {
   for (const field of ['name','style','category','description']) assert.ok(p[field]?.trim());
   assert.equal(Object.hasOwn(p,'price'),false);
   assert.equal(Object.hasOwn(p,'inStock'),false);
 }
});
test('search supports multiple words, style aliases and no matches',()=>{
 assert.ok(filterProducts(index,'hazy ipa').length >= 1);
 assert.ok(filterProducts(index,'scotch whisky').length >= 1);
 assert.ok(filterProducts(index,'xxqq nonexistent').length === 0);
 assert.equal(normalize('Rosé'), 'rose');
 assert.equal(filterProducts(index,"BTAC","Whiskey").length,6);
 assert.ok(filterProducts(index,"Stagg Jr").some(p=>p.name==="Stagg Kentucky Straight Bourbon"));
 assert.ok(filterProducts(index,"Fortaleza","Tequila & Mezcal").length>=5);
});
test('department filter and reverse alphabet order',()=>{
 const list=filterProducts(index,'','Whiskey','za');
 assert.ok(list.length > 10 && list.every(p => p.category === 'Whiskey'));
 assert.deepEqual(list,filterProducts(index,'','Whiskey','az').reverse());
});
test('Hoegarden spelling and geographic intent',()=>{
 assert.equal(filterProducts(index,'hoegarden beer near me')[0].name,'Hoegaarden Belgian White');
});
