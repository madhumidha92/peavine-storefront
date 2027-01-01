import './staff.css';

export const dynamic='force-dynamic';
export const metadata={title:'Peavine · Store administration',robots:{index:false,follow:false}};

export default function Layout({children}:{children:React.ReactNode}) {
    return <html lang="en"><body>{children}</body></html>;
}
