'use client';
import {useEffect,useState} from 'react';
import {call,message,Stats,User,Store} from './client';
import {Login,Mark} from './Login';
import {Products} from './Products';
import {Accounts,History} from './Accounts';

const icons={
    dashboard:'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z',
    products:'M12 2 2 7v10l10 5 10-5V7L12 2ZM2 7l10 5 10-5M12 12v10M7 4.5l10 5',
    users:'M16 21v-2a5 5 0 0 0-5-5H7a5 5 0 0 0-5 5v2M13 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0M17 4q6 3 0 6M18 14q4 1 4 6',
    audit:'M3 4v6h6M3 10a9 9 0 1 1 1 7M12 7v5l4 2',
    settings:'M4 11h16v10H4z M7 11V7a5 5 0 0 1 10 0v4M12 15v2',
    menu:'M3 6h18M3 12h18M3 18h18',logout:'M10 3H4v18h6M9 12h13l-5-5M22 12l-5 5',
    store:'M4 11v10h16V11M3 9l2-6h14l2 6q-2 5-6 1-3 4-6 0-4 4-6-1ZM9 21v-6h6v6',
    image:'M3 4h18v16H3zM3 17l6-6 4 4 3-3 5 5M16 8h.1',
    check:'M3 12l6 6 12-12',review:'M12 3 2 21h20L12 3ZM12 10v4M12 17v.1',
    layers:'M2 7l10-5 10 5-10 5L2 7ZM2 12l10 5 10-5M2 17l10 5 10-5'
};
function Icon({name}:{name:keyof typeof icons}) {
    return <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.65"
        strokeLinejoin="round" strokeLinecap="round" aria-hidden><path d={icons[name]}/></svg>;
}
const pages={dashboard:'Dashboard',products:'Products',users:'Staff accounts',audit:'Audit log',settings:'Security'};
type Page=keyof typeof pages;

function Dashboard({stats:s}:{stats:Stats}) {
    const percent=s.total?Math.round(100*s.photographed/s.total):0;
    const metrics=[
        ['products','Total products',s.total,s.reference+' reference only'],
        ['check','Active products',s.active,s.hidden+' hidden at this store'],
        ['layers','Product variants',s.variants,s.brands+' brands'],
        ['review','Need review',s.review,'Incomplete product data']
    ] as const;
    return <>
        <div className="heading"><div><h1>Catalog overview</h1><p>Product coverage and verification for this store.</p></div>
            <a className="primary" href="/admin/products">View products <span aria-hidden>→</span></a></div>
        <div className="metrics">{metrics.map(([icon,title,count,note])=>
            <article key={icon}><div><i><Icon name={icon}/></i>{title}</div><strong>{count.toLocaleString()}</strong><small>{note}</small></article>)}</div>
        <div className="split">
            <article><h2>Photo coverage</h2><div className="coverage">
                <div className="ring" style={{background:'conic-gradient(#b68436 '+percent+'%,#e8edf1 0)'}}>
                    <div><strong>{percent}%</strong><small>With photos</small></div></div>
                <div className="legend"><p><span>Photographed</span><b>{s.photographed}</b></p>
                    <p><span>Missing photo</span><b>{s.missing}</b></p>
                    <a href="/admin/products#missing">Review missing photos →</a></div>
            </div></article>
            <article><h2>Store verification</h2>
                {([['Verified pricing',s.priced],['Verified inventory',s.verified]] as const).map(([label,n])=>
                    <div key={label} className="track"><div>{label} <b>{n} / {s.total}</b></div><progress value={n} max={s.total||1}/></div>)}
                <small>Only current, verified records count. Missing stock is unknown.</small>
            </article>
        </div>
        <article><h2>Departments <span className="badge">{s.categories}</span></h2>
            <div className="tags">{s.departments.map(d=><a key={d} href={'/admin/products#category='+encodeURIComponent(d)}>{d}</a>)}
                {!s.categories && <p>No departments listed.</p>}</div></article>
    </>;
}

function Workspace({section,store,user}:{section:Page;store:Store;user:User}) {
    const [stats,setStats]=useState<Stats>();
    const [error,setError]=useState('');
    useEffect(()=>{
        if (section==='dashboard'||section==='products')
            call<Stats>('overview',{store:store.id}).then(setStats).catch(e=>setError(message(e)));
    },[store.id,section]);
    if (error) return <p role="alert">{error}</p>;
    if (section==='settings') return <Accounts user={user} store={store} self/>;
    if (section==='users' && store.role==='OWNER') return <Accounts user={user} store={store}/>;
    if (section==='audit' && store.role!=='EMPLOYEE') return <History store={store}/>;
    if (section!=='dashboard' && section!=='products') return <p role="alert">You don’t have access to this section.</p>;
    if (!stats) return <p role="status">Loading catalog…</p>;
    return section==='dashboard'?<Dashboard stats={stats}/>:<Products store={store} stats={stats}/>;
}

export default function Console({section}:{section:string}) {
    const [user,setUser]=useState<User>();
    const [selected,setSelected]=useState('');
    const [error,setError]=useState('');
    const [collapsed,setCollapsed]=useState(false);
    useEffect(()=>{
        if (section==='login') return;
        call<User>('me').then(data=>{
            if (!data.stores.length) throw Error('No assigned stores. Contact an owner.');
            setSelected(data.stores.find(s=>s.id===sessionStorage.getItem('staff-store'))?.id||data.stores[0].id);
            setUser(data);
        }).catch(e=>setError(message(e)));
        const resume=(e:PageTransitionEvent)=>{if(e.persisted)location.reload();};
        window.addEventListener('pageshow',resume);
        return ()=>window.removeEventListener('pageshow',resume);
    },[section]);
    if (section==='login') return <Login/>;
    const store=user?.stores.find(s=>s.id===selected);
    if (!user || !store) return <main role="status">{error||'Checking session…'}</main>;
    const page=section as Page;
    async function logout(){
        try {await call('logout',{});sessionStorage.removeItem('staff-store');location.replace('/admin/login');}
        catch(e){setError(message(e));}
    }
    return <div className={'app'+(collapsed?' toggle':'')}>
        <aside><Mark/><nav aria-label="Administration">
            {(Object.keys(pages) as Page[]).filter(key=>!(key==='users'&&store.role!=='OWNER') &&
                !(key==='audit'&&store.role==='EMPLOYEE')).map(key=>
                <a key={key} href={'/admin/'+key} aria-current={section===key?'page':undefined} aria-label={pages[key]}>
                    <Icon name={key}/><span>{pages[key]}</span></a>)}
        </nav><div className="identity"><b>{user.name}</b><small>{store.role.toLowerCase()}</small></div>
        <button onClick={logout} aria-label="Sign out"><Icon name="logout"/><span>Sign out</span></button></aside>
        <div className="work"><header><button aria-label="Toggle navigation" onClick={()=>setCollapsed(!collapsed)}><Icon name="menu"/></button>
            <b>{pages[page]}</b><div className="location"><Icon name="store"/>
            <span aria-hidden className="storeCode">{store.store_code} ▾</span>
            <select aria-label="Store" value={selected} onChange={e=>{
                setSelected(e.target.value);sessionStorage.setItem('staff-store',e.target.value);setCollapsed(false);
            }}>{user.stores.map(s=><option key={s.id} value={s.id}>{s.store_code} · {s.name}</option>)}</select></div></header>
            <main>{error && <p role="alert">{error}</p>}<Workspace key={store.id} section={page} store={store} user={user}/></main>
        </div></div>;
}
