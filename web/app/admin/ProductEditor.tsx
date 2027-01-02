import {FormEvent,useState} from 'react';
import {call,EditConflict,message,Store} from './client';

type Content={style:string;description:string;title:string;metaDescription:string};
type Scope={store:string;code:string;version:number;visible:boolean};
export type EditorState={
    revision:{product:number;listing:number;seo:number};
    content:Content;sharedStores:Scope[];visible:boolean;canHide:boolean;canPublish:boolean;
};
export type Mode='shared'|'listing';
type Props={
    store:Store;product:string;state:EditorState;mode:Mode;busy:boolean;
    setBusy:(value:boolean)=>void;cancel:()=>void;saved:()=>void;reload:()=>Promise<void>;
};

export function ProductEditor({store,product,state,mode,busy,setBusy,cancel,saved,reload}:Props) {
    const [content,setContent]=useState(state.content);
    const [error,setError]=useState('');
    const [conflict,setConflict]=useState(false);
    const shared=mode==='shared';
    const action=shared?'Save changes':state.visible?'Hide listing':'Publish listing';
    const unchanged=shared && (Object.keys(content) as (keyof Content)[]).every(k=>content[k].trim()===state.content[k]);
    const invalid=shared && Object.values(content).some(text=>/[<>\x00-\x1F\x7F-\x9F]/.test(text));
    function field(key:keyof Content,maxLength:number) {
        return {value:content[key],maxLength,onChange:(e:React.ChangeEvent<HTMLInputElement|HTMLTextAreaElement>)=>
            setContent({...content,[key]:e.target.value})};
    }
    async function submit(event:FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (busy || conflict || unchanged || invalid) return;
        const password=event.currentTarget.elements.namedItem('confirmation') as HTMLInputElement;
        const confirmation=password.value;
        password.value='';
        setBusy(true);
        setError('');
        try {
            await call('edit',{store:store.id,product,revision:state.revision,confirmation,
                ...(shared?{sharedStores:state.sharedStores,content}:{visible:!state.visible})});
            saved();
        } catch(e) {
            setConflict(e instanceof EditConflict);
            setError(message(e));
        } finally {setBusy(false);}
    }
    async function discard() {
        setBusy(true);
        try {await reload();}
        catch(e) {setError(message(e));}
        finally {setBusy(false);}
    }
    return <form className="editor" onSubmit={submit}>
        {shared?<><div className="impact">
            <b>Shared product details</b>
            <p>Changes apply to every store listed here. Visible listings update within 30 seconds.</p>
            {state.sharedStores.map(s=><span key={s.store}>{s.code} · {s.visible?'Visible':'Hidden'}</span>)}
        </div>
        <label>Style<input {...field('style',100)}/></label>
        <label>Description<textarea rows={4} {...field('description',1200)}/></label>
        <h3>Search metadata</h3>
        <small>Leave either field blank to use the storefront default. Use plain text throughout.</small>
        <label>Page title<input {...field('title',100)}/></label>
        <label>Meta description<textarea rows={2} {...field('metaDescription',240)}/></label>
        </>:<div className="impact">
            <b>{store.store_code} · {state.visible?'Visible → Hidden':'Hidden → Visible'}</b>
            <p>{state.visible?'This removes the product from this store’s catalog and pickup inquiries. Existing pickup lists may need updating.':
                'Confirm the product and its copy are approved for public display at this store. This publishes a reference listing without an offer.'}</p>
            <p>Other stores stay unchanged. Allow up to 30 seconds for the public catalog to refresh.</p>
        </div>}
        {invalid && <p role="alert">Remove line breaks, control characters and angle brackets before saving.</p>}
        {error && !invalid && <p role="alert">{error}</p>}
        {!conflict && <label>Current password<input type="password" name="confirmation" required maxLength={256}
            autoComplete="current-password"/></label>}
        <div className="editorActions">
            {conflict?<button type="button" className="primary" disabled={busy} onClick={discard}>Discard and reload</button>:
                <button className="primary" disabled={busy||unchanged||invalid}>{busy?'Saving…':action}</button>}
            <button type="button" disabled={busy} onClick={cancel}>Cancel</button>
        </div>
    </form>;
}
