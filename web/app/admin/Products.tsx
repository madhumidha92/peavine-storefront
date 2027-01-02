import {useEffect,useState,useRef} from 'react';
import {EditorState,Mode,ProductEditor} from './ProductEditor';
import {call,message,Stats,Store} from './client';

type Item={id:string;name:string;brand:string|null;category:string|null;slug:string;style:string;
    description:string;active:boolean;visible:boolean;photo:boolean;image:string|null;variants:number;
    priced:boolean;verified:boolean;credit:string;license_url:string;source_url:string};
type Pack={id:string;active:boolean;sku:string;barcodes:string;unit_volume:number;unit_measure:string;
    pack_quantity:number;container_type:string;fresh:boolean;available_to_sell:number|null;amount:number|null};
type Detail={item:Item;packages:Pack[];editor:EditorState};
type Results={items:Item[];total:number};

function ProductDialog({data,close,saved,store,refresh}:{
    data:Detail;close:()=>void;saved:()=>void;store:Store;refresh:(detail:Detail)=>void;
}) {
    const [mode,setMode]=useState<Mode>();
    const [busy,setBusy]=useState(false);
    const heading=useRef<HTMLHeadingElement>(null);
    const state=data.editor;
    const dialog=useRef<HTMLDialogElement>(null);
    useEffect(()=>{dialog.current?.showModal();},[]);
    useEffect(()=>{
        if (dialog.current) dialog.current.scrollTop=0;
        heading.current?.focus({preventScroll:true});
    },[mode]);
    const p=data.item;
    async function reload(){
        refresh(await call<Detail>('detail',{store:store.id,product:p.id}));
        setMode(undefined);
    }
    return <dialog className="productDialog" ref={dialog} onCancel={e=>{if(busy)e.preventDefault();}} onClose={close} aria-labelledby="name">
        <button className="right" disabled={busy} onClick={close}>Close</button>
        <span className="eyebrow">{mode==='shared'?'Edit product':mode==='listing'?'Store visibility':'Product details'}</span>
        <h2 ref={heading} tabIndex={-1} id="name">{p.name}</h2>
        {mode?<ProductEditor state={state} mode={mode} store={store} product={p.id} busy={busy} setBusy={setBusy}
            cancel={()=>setMode(undefined)} saved={saved} reload={reload}/>:<>
        <div className="editorActions">
            {state.sharedStores.length>0 && <button className="primary" onClick={()=>setMode('shared')}>Edit details</button>}
            {state.canHide && <button onClick={()=>setMode('listing')}>Hide at this store</button>}
            {state.canPublish && <button onClick={()=>setMode('listing')}>Publish at this store</button>}
        </div>
        {store.role==='OWNER' && !state.sharedStores.length && <p>Shared edits require an owner for all listed stores.</p>}
        {!p.visible && !state.canPublish && store.role!=='EMPLOYEE' && <p>Publication needs owner access and an eligible listing.</p>}
        {p.image && <figure><img width="96" src={'/photos/'+p.image} alt={p.name}/>
            <figcaption><a href={p.source_url}>{p.credit}</a> · <a href={p.license_url}>License</a></figcaption></figure>}
        <p>{p.description}</p>
        <dl>{Object.entries({'Product UUID':p.id,Slug:p.slug,Brand:p.brand,Category:p.category,Style:p.style,
            Status:p.active?'Active':'Inactive','Store listing':p.visible?'Visible':'Hidden',
            Image:p.photo?'Mapped':'Missing',Pricing:p.priced?'Verified':'Unknown',Inventory:p.verified?'Verified':'Unknown'})
            .map(([label,value])=><div key={label}><dt>{label}</dt><dd>{value||'Unknown'}</dd></div>)}</dl>
        <h3>Packages</h3>
        {!data.packages.length && <p>Reference product. No verified package, price or stock record.</p>}
        {data.packages.map(v=><article key={v.id}>
            <b>{v.sku||'SKU unknown'} · {v.active?'Active':'Inactive'}</b>
            <p>{v.pack_quantity||'—'} × {v.unit_volume||'—'} {v.unit_measure} {v.container_type}</p>
            <p>Barcodes · {v.barcodes||'Unknown'}</p>
            <p>Verified price · {v.amount==null?'Unknown':'$'+v.amount.toFixed(2)}</p>
            <p>Available · {v.available_to_sell??(v.fresh===false?'Unknown (stale)':'Unknown')}</p>
        </article>)}
        </>}
    </dialog>;
}
export function Products({store,stats}:{store:Store;stats:Stats}) {
    const [filters,setFilters]=useState<Record<string,string>>({});
    const [page,setPage]=useState(0);
    const [error,setError]=useState('');
    const [data,setData]=useState<Results>();
    const [detail,setDetail]=useState<Detail>();
    const [notice,setNotice]=useState('');
    const [revision,setRevision]=useState(0);
    function saved() {
        setDetail(undefined);
        setNotice('Saved. Allow up to 30 seconds for the public catalog to refresh.');
        setRevision(r=>r+1);
    }
    useEffect(()=>{
        if (location.hash==='#missing') setFilters({photo:'false'});
        else if (location.hash.startsWith('#category=')) setFilters({category:decodeURIComponent(location.hash.slice(10))});
    },[]);
    useEffect(()=>{
        let live=true;
        setData(undefined);setError('');
        const timer=setTimeout(()=>{
            const params:Record<string,unknown>={store:store.id,page,...filters};
            for (const key of ['photo','inventory','active']) params[key]=filters[key]?filters[key]==='true':null;
            call<Results>('products',params).then(r=>{if(live)setData(r);}).catch(e=>{if(live)setError(message(e));});
        },220);
        return ()=>{live=false;clearTimeout(timer);};
    },[page,filters,store.id,revision]);
    function field(key:string) {
        return {value:filters[key]||'',onChange:(e:React.ChangeEvent<HTMLInputElement|HTMLSelectElement>)=>{
            setFilters({...filters,[key]:e.target.value});setPage(0);
        }};
    }
    return <><div className="heading"><div><h1>Products</h1><p>{store.role==='EMPLOYEE'?'Read-only catalog':'Catalog'} · {store.store_code}</p></div>
        <button onClick={()=>{setFilters({});setPage(0);history.replaceState(null,'',location.pathname);}}>Clear filters</button></div>
        <article className="filters"><label>Product name<input type="search" placeholder="Search catalog" {...field('search')}/></label>
            {([['category','Category',stats.departments],['brand','Brand',stats.labels]] as const).map(([key,label,values])=>
                <label key={key}>{label}<select {...field(key)}><option value="">All</option>
                    {values.map(v=><option key={v}>{v}</option>)}</select></label>)}
            {[['active','Status','Active','Inactive'],['photo','Photo','Available','Missing'],
              ['inventory','Inventory','Verified','Unverified or missing']].map(([key,label,yes,no])=>
                <label key={key}>{label}<select {...field(key)}><option value="">All</option>
                    <option value="true">{yes}</option><option value="false">{no}</option></select></label>)}
            <label>Sort by<select {...field('sort')}><option value="">Name A–Z</option><option value="reverse">Name Z–A</option>
                <option value="category">Category</option><option value="brand">Brand</option><option value="variants">Most variants</option></select></label>
        </article>
        {notice && <p role="status">{notice}</p>}
        {error && <p role="alert">{error}</p>}
        {!data && !error && <p role="status">Loading products…</p>}
        {data && <article><h2>{data.total} {data.total===1?'product':'products'}</h2>
            {data.items.length?<div className="scroll"><table aria-label="Store products"><thead><tr>
                {['Product','Brand','Category','Status','Listing','Variants','Price','Inventory'].map(h=><th key={h}>{h}</th>)}
            </tr></thead><tbody>{data.items.map(p=><tr key={p.id}>
                <td><button className="link" onClick={()=>call<Detail>('detail',{store:store.id,product:p.id})
                    .then(d=>{setNotice('');setDetail(d);}).catch(e=>setError(message(e)))}>
                    {p.image?<img width="25" height="32" alt="" src={'/photos/'+p.image}/>:<span className="stub">—</span>}{p.name}</button></td>
                <td>{p.brand||'Unknown'}</td><td>{p.category||'Unknown'}</td><td>{p.active?'Active':'Inactive'}</td>
                <td>{p.visible?'Visible':'Hidden'}</td><td>{p.variants}</td>
                <td>{p.priced?'Verified':'Unknown'}</td><td>{p.verified?'Verified':'Unknown'}</td>
            </tr>)}</tbody></table></div>:<p>No products match these filters.</p>}
            <div className="pager"><button disabled={!page} onClick={()=>setPage(page-1)}>Previous</button>
                Page {page+1} of {Math.max(1,Math.ceil(data.total/20))}
                <button disabled={(page+1)*20>=data.total} onClick={()=>setPage(page+1)}>Next</button></div></article>}
        {detail && <ProductDialog data={detail} store={store} refresh={setDetail} saved={saved} close={()=>setDetail(undefined)}/>}</>;
}
