try {
    const response = await fetch('/api/tobacco-reference');
    if (response.ok) {
        const data = await response.json();
        for (const key of ['cigarette', 'pouch']) {
            const root = document.getElementById(key+'Reference');
            if (!Array.isArray(data[key]) || !data[key].length) continue;
            const caption = document.createElement('strong');
            caption.textContent = 'Owner review';
            const ul = document.createElement('ul'); ul.className = 'counterRef';
            for (const name of data[key]) {
                const item = document.createElement('li'); item.textContent = name; ul.append(item);
            }
            root.append(caption, ul); root.hidden = false;
            document.getElementById('counterDraft').hidden = false;
        }
    }
} catch { /* The public category overview works without the brand-reference endpoint. */ }
