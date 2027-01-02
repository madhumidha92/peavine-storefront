import Console from '../Console';
import {notFound,redirect} from 'next/navigation';

export default async function Page({params}:{params:Promise<{section?:string[]}>}) {
    const {section}=await params;
    if (!section) redirect('/admin/dashboard');
    if (section.length!==1 || !['login','dashboard','products','users','settings','audit'].includes(section[0])) notFound();
    return <Console section={section[0]}/>;
}
