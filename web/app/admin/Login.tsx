import {useState,FormEvent} from 'react';
import {call,message} from './client';

type Step={step:'setup'|'verify'|'done';key?:string;change?:boolean;codes?:string[]};
export function Mark() {
    return <div className="mark"><img src="/logo.jpg" alt=""/><div><b>Peavine</b><small>Fine Wine &amp; Spirits</small></div></div>;
}
export function Login() {
    const [step,setStep]=useState<Step>();
    const [busy,setBusy]=useState(false);
    const [error,setError]=useState('');
    async function submit(e:FormEvent<HTMLFormElement>) {
        e.preventDefault();
        const form=e.currentTarget;
        setBusy(true);setError('');
        try {
            const response=await call<Step>('login',Object.fromEntries(new FormData(form)));
            if (response.step==='done' && !response.codes?.length) location.replace('/admin/dashboard');
            else setStep(response);
        } catch (ex) { setError(message(ex)); }
        finally { setBusy(false); }
    }
    return <main className="login"><section><Mark/><div className="sign">
        {step?.step==='done'?<>
            <h1>Save your recovery codes</h1><p>Each code works once. Keep these private in a password manager. They won’t appear again.</p>
            <div className="codes">{step.codes?.map(c=><code key={c}>{c}</code>)}</div>
            <a className="primary" href="/admin/dashboard">I saved my codes</a></>:
        <form method="post" onSubmit={submit}>
            <span className="eyebrow">Store administration</span>
            <h1>{!step?'Staff sign in':step.key?'Set up your authenticator':'Verify your identity'}</h1>
            <div hidden={!!step}>
                <label>Email address<input type="email" autoComplete="username" name="email" required/></label>
                <label>Password<input type="password" autoComplete="current-password" name="password" required/></label>
            </div>
            {step && <>
                {step.key?<><p>Add a time-based account named Peavine to your authenticator app using this setup key. Enter the six-digit code within 10 minutes.</p>
                    <code className="setup">{step.key}</code></>:<p>Use your authenticator or a single-use recovery code.</p>}
                {step.change && <label>New password (15–256 characters)<input type="password" name="replacement" required minLength={15} maxLength={256} autoComplete="new-password"/></label>}
                <label>Verification code<input name="code" autoComplete="one-time-code" required maxLength={32}/></label>
            </>}
            {error && <p role="alert">{error}</p>}
            <button className="primary" disabled={busy}>{busy?'Checking…':step?'Verify and sign in':'Continue'}</button>
            {step && <a href="/admin/login">Start over</a>}
        </form>}
    </div></section></main>;
}
