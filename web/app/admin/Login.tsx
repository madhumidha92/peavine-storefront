import {useState,useEffect,FormEvent} from 'react';
import {call,message} from './client';

type Step={step:'setup'|'email'|'verify'|'recovery'|'done';key?:string;change?:boolean;enroll?:boolean;codes?:string[]};
export function Mark() {
    return <div className="mark"><img src="/logo.jpg" alt=""/><div><b>Peavine</b><small>Fine Wine &amp; Spirits</small></div></div>;
}
export function Login() {
    const [step,setStep]=useState<Step>();
    const [busy,setBusy]=useState(false);
    const [error,setError]=useState('');
    const [address,setAddress]=useState('');
    const [seconds,setSeconds]=useState(0);
    const email=step?.step==='email';
    const recovery=step?.step==='recovery';
    useEffect(()=>{
        if (seconds<=0) return;
        const timer=setTimeout(()=>setSeconds(s=>s-1),1000);
        return ()=>clearTimeout(timer);
    },[seconds]);
    async function submit(e:FormEvent<HTMLFormElement>) {
        e.preventDefault();
        if (busy) return;
        const form=e.currentTarget;
        const action=(e.nativeEvent as SubmitEvent).submitter?.getAttribute('value');
        const data=new FormData(form);
        if (action==='resend') {
            data.delete('code');
            data.delete('replacement');
        }
        setBusy(true);setError('');
        try {
            const response=await call<Step>('login',{...Object.fromEntries(data),recovery:action==='recover'});
            if (response.step==='email') {
                setAddress(String(data.get('email')));
                const input=form.elements.namedItem('code') as HTMLInputElement|null;
                if (input) {input.value='';input.focus();}
                setSeconds(60);
            }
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
            <h1>{!step?'Staff sign in':email?step.enroll?'Confirm your email':'Check your email':
                recovery?'Use a recovery code':step.key?'Set up your authenticator':'Verify your identity'}</h1>
            <div hidden={!!step}>
                <label>Email address<input type="email" autoComplete="username" name="email" required/></label>
                <label>Password<input type="password" autoComplete="current-password" name="password" required/></label>
            </div>
            {step && <>
                {email?<p role="status">We sent a six-digit code to <b>{address}</b>. Enter the latest code in this browser within five minutes.</p>:
                recovery?<p>Enter one of the single-use codes you saved during setup.</p>:
                step.key?<><p>Add a time-based account named Peavine to your authenticator app using this setup key. Enter the six-digit code within 10 minutes.</p>
                    <code className="setup">{step.key}</code></>:<p>Use your authenticator or a single-use recovery code.</p>}
                {step.change && <label>New password (15–256 characters)<input type="password" name="replacement" required minLength={15} maxLength={256} autoComplete="new-password"/></label>}
                <label>{recovery?'Recovery code':'Verification code'}<input key={step.step}
                    type="text" name="code" autoComplete="one-time-code" required autoFocus
                    inputMode={email?'numeric':'text'} pattern={email?'[0-9]{6}':undefined} maxLength={email?6:32}/></label>
            </>}
            {error && <p role="alert">{error}</p>}
            <button className="primary" disabled={busy}>{busy?'Checking…':step?'Verify and sign in':'Continue'}</button>
            {email && <><button type="submit" value="resend" formNoValidate disabled={busy||seconds>0}>
                {seconds>0?'Resend code in '+seconds+'s':'Resend code'}</button>
                <small>Check your spam folder. A new code replaces the previous one.</small></>}
            {(!step || (email && !step.enroll)) && <button type="submit" value="recover" formNoValidate={!!step}
                disabled={busy}>Use a recovery code</button>}
            {step && <a href="/admin/login">Start over</a>}
        </form>}
    </div></section></main>;
}
