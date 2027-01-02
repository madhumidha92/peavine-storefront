import {FormEvent,useState,useEffect} from 'react';
import {call,message,time,Store,User} from './client';

type Staff={id:string;display_name:string;email:string;role:string;active:boolean;enabled:boolean;
    enrolled:boolean;must_change:boolean;last_login:string|null};
type Event={occurred_at:string;actor_id:string;action:string;entity_id:string;previous_value:string;
    updated_value:string;success:boolean;correlation_id:string};
export function History({store}:{store:Store}) {
    const [rows,setRows]=useState<Event[]>();
    const [error,setError]=useState('');
    useEffect(()=>{call<Event[]>('audit',{store:store.id}).then(setRows).catch(e=>setError(message(e)));},[store.id]);
    return <><h1>Audit log</h1><p>Latest 100 {store.role==='MANAGER'?'operational ':''}events · {store.store_code}</p>
        {error?<p role="alert">{error}</p>:!rows?<p role="status">Loading events…</p>:!rows.length?<p>No events to display.</p>:
        <article className="scroll"><table aria-label="Audit log"><thead><tr>
            {['Local time','Action','Result','Actor ID','Subject ID','Change','Request ID'].map(h=><th key={h}>{h}</th>)}
        </tr></thead><tbody>{rows.map((r,i)=><tr key={i}><td>{time(r.occurred_at)}</td><td>{r.action}</td>
            <td>{r.success?'Success':'Failed'}</td><td>{r.actor_id||'Unknown'}</td><td>{r.entity_id||'—'}</td>
            <td>{r.previous_value||'—'} → {r.updated_value||'—'}</td><td>{r.correlation_id}</td></tr>)}</tbody></table></article>}</>;
}

export function Accounts({user,store,self=false}:{user:User;store:Store;self?:boolean}) {
    const [rows,setRows]=useState<Staff[]>();
    const [target,setTarget]=useState<Staff>();
    const [action,setAction]=useState(self?'PASSWORD':'');
    const [error,setError]=useState('');
    const [notice,setNotice]=useState('');
    const [busy,setBusy]=useState(false);
    const [refresh,setRefresh]=useState(0);
    useEffect(()=>{
        if (!self) call<Staff[]>('users',{store:store.id}).then(setRows).catch(e=>setError(message(e)));
    },[store.id,self,refresh]);
    async function submit(e:FormEvent<HTMLFormElement>) {
        e.preventDefault();setBusy(true);setError('');setNotice('');
        const form=e.currentTarget;
        try {
            await call('change',{action,target:target?.id,store:store.id,...Object.fromEntries(new FormData(form))});
            form.reset();
            if (self || target?.id===user.id) {location.replace('/admin/login');return;}
            setAction('');setTarget(undefined);setNotice('Changes saved.');setRefresh(n=>n+1);
        } catch(ex){setError(message(ex));}
        finally {setBusy(false);}
    }
    const create=action==='CREATE';
    const manage=(row?:Staff)=>{setTarget(row);setAction(row?'ASSIGN':'CREATE');setError('');setNotice('');};
    return <>
        <div className="heading"><h1>{self?'Account security':'Staff accounts'}</h1>
            {!action && <button className="primary" onClick={()=>manage()}>+ Add account</button>}</div>
        {notice && <p role="status">{notice}</p>}
        {error && <p role="alert">{error}</p>}
        {self && <p>{user.name} · {store.role} · {store.store_code} · {user.emailVerified?'Email verification enabled':'Authenticator enabled'}</p>}
        {action?<article className="account"><h2>{self?'Change password':create?'Create account':target?.display_name}</h2>
            <form method="post" onSubmit={submit}>
            {create && <><label>Display name<input name="name" maxLength={100} required/></label>
                <label>Email address<input type="email" name="email" maxLength={254} required/></label></>}
            {target && <label>Action<select value={action} onChange={e=>setAction(e.target.value)}>
                <option value="ASSIGN">Assign role or store</option>
                <option value="REMOVE">Revoke access to this store</option>
                <option value={target.active?'DISABLE':'ACTIVATE'}>{target.active?'Disable':'Activate'} account</option>
                <option value="REVOKE">Revoke all sessions</option>
                {target.id!==user.id && <><option value="RESET_PASSWORD">Reset password</option><option value="RESET_MFA">Reset verification</option></>}
            </select></label>}
            {action==='ASSIGN' && <label>Store<select name="destination" defaultValue={store.id}>
                {user.stores.filter(s=>s.role==='OWNER').map(s=><option key={s.id} value={s.id}>{s.store_code}</option>)}</select></label>}
            {(create||action==='ASSIGN') && <label>Role<select name="role" defaultValue={target?.role||'EMPLOYEE'}>
                <option>EMPLOYEE</option><option>MANAGER</option><option>OWNER</option></select></label>}
            {(create||self||action==='RESET_PASSWORD') && <label>{self?'New':'Temporary'} password (15–256 characters)
                <input name="password" type="password" minLength={15} maxLength={256} required autoComplete="new-password"/></label>}
            <p>{create?'Deliver the temporary password privately. First sign-in requires a new password and authenticator.':
                'Saving revokes all sessions for this account across every store.'}</p>
            <label>Confirm your current password<input type="password" name="confirmation" autoComplete="current-password" required/></label>
            <button className="primary" disabled={busy}>{busy?'Saving…':'Save changes'}</button>{' '}
            {!self && <button type="button" onClick={()=>{setAction('');setError('');}}>Cancel</button>}
        </form></article>:!rows?<p>Loading accounts…</p>:<article className="scroll">
            <table aria-label="Staff accounts"><thead><tr>{['Staff member','Role','Account','MFA','Last login','Actions'].map(h=><th key={h}>{h}</th>)}</tr></thead>
            <tbody>{rows.map(r=><tr key={r.id}><td><b>{r.display_name}</b><small>{r.email}</small></td><td>{r.enabled?r.role:'Revoked'}</td>
                <td>{!r.active?'Disabled':r.must_change?'Password pending':'Active'}</td><td>{r.enrolled?'Enrolled':'Pending'}</td>
                <td>{time(r.last_login)}</td><td><button onClick={()=>manage(r)}>Manage</button></td></tr>)}</tbody></table></article>}
    </>;
}
