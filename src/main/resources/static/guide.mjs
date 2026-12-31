const icons={
 wine:'<path d="M22 10h20l3 15c1.5 8-4 14-13 14s-14.5-6-13-14l3-15Zm10 29v15m-11 0h22M20 25h24"/>',
 spirits:'<path d="M27 8h10v13l9 6v25H18V27l9-6V8Zm0 7h10M18 32h28m-21 6h14v8H25z"/>',
 beer:'<path d="M14 24h34v28H14V24Zm33 3h5c8 0 8 14 0 14h-4M24 30v15m13-15v15M14 24c-3-4 2-10 7-9 3-6 12-7 16-1 7-3 14 3 11 10"/>',
 ready:'<path d="M23 10h18l5 7v33l-4 5H22l-4-5V17l5-7Zm-4 9h26m-26 29h26m-18-18 12 10m1-12-14 14"/>',
 mix:'<path d="m23 18 17 4-7 33-19-4 9-33Zm1-7 19 4-2 7-19-4 2-7Zm15 23 12-10m-7 21 11-4m-12 9 10 3"/>',
 gifts:'<path d="M14 27h36v27H14V27Zm-3-9h42v9H11zm21 0v36m0-36c-15 0-18-9-12-11 6-2 12 11 12 11Zm0 0c15 0 18-9 12-11-6-2-12 11-12 11Z"/>'
};
export const departments=[
 ['wine','Wine','#722d40','Cabernet, Pinot Noir, Chardonnay, Sauvignon Blanc, rosé and sparkling. Go by grape, by style or by what’s on the dinner table.'],
 ['spirits','Spirits','#80512e','Bourbon, rye, Scotch and other whiskies, plus tequila, mezcal, vodka, gin, rum, brandy and liqueurs.'],
 ['beer','Beer & Craft','#36534e','Explore craft IPAs, pilsners, lagers, stouts and familiar classics.'],
 ['ready','Ready to Drink','#244858','Canned cocktails, hard seltzers and other ready-to-drink options.'],
 ['mix','Mixers & Bar','#596044','Tonic, ginger beer, bitters and other cocktail staples. Start with a drink you like and build from there.'],
 ['gifts','Gifting','#49364e','Explore sparkling wine, sipping spirits and seasonal gift sets. Ask about current gift-set availability.']
].map(([id,name,color,description])=>({id,name,color,description,icon:icons[id]}));
export function guide(q){
 q=q.toLowerCase();
 if(/hours|open|clos(e|ing)|address|where|phone|direction|locat/.test(q)) return 'You’ll find us at 4794 N Virginia St, Reno, NV 89506. Our regular hours are Sunday–Thursday 8 AM–10 PM and Friday–Saturday 8 AM–11 PM. Call (775) 357-9631 to check holiday hours.';
 if(/in stock|availab|do you have|do you carry|how much|price|reserve|deliver|ship|pickup/.test(q))return 'I don’t have live inventory, pricing or order information. Message the team below or call (775) 357-9631 with the product name, size or vintage.';
 if(/gift|present|celebrat/.test(q))return 'For a wine drinker, start with sparkling wine or a red in a style they already enjoy. For a whiskey fan, ask the team about bourbon, rye or Scotch. Gift sets vary, so call ahead if you have one in mind.';
 if(/dinner|paring|pairing|food|steak|fish|salmon/.test(q))return 'Try Cabernet with a rich steak, Pinot Noir with mushrooms or roast chicken, or Sauvignon Blanc with lemony fish. What’s on the menu? The team can help narrow it down.';
 if(/home bar|cocktail|mixers|tonic|bitters/.test(q))return 'Start with the drinks you make most. For an Old Fashioned, look for bourbon or rye and bitters. For a Margarita, start with blanco tequila, orange liqueur and lime. The Mixers & Bar aisle is a good next stop.';
 if(/beer|lager|ipa|stout|pilsner/.test(q))return 'Try a crisp lager or pilsner, an IPA if you like hops, or a stout for a darker roasted style. Check the Beer & Craft department or call for a particular brewery.';
 if(/ready.to.drink|seltzer|rtd/.test(q))return 'Start in Ready to Drink for canned cocktails and hard seltzers. Call the store for a specific brand or pack size.';
 if(/whisk|bourbon|rye|scotch/.test(q))return 'Bourbon often leans toward caramel and vanilla. Rye tends to be spicier. Scotch can range from fruity and light to smoky and rich. Browse Spirits or ask the team about a specific bottle.';
 if(/spirit|tequila|mezcal|vodka|gin|rum|brandy/.test(q))return departments[1].description+' Call the store for a specific bottle.';
 if(/wine|red|white|rosé|champagne|sparkling/.test(q))return departments[0].description+' Call the store to check a particular producer or vintage.';
 return 'You can explore wine, spirits, beer, ready-to-drink cocktails, mixers and gifts. For a particular bottle, price or vintage, call (775) 357-9631 or message the team.';
}
