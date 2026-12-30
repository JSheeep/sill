import glob
R='/tmp/ic/f/node_modules/'
def F(name,pat,w='100 900'):
    c=[x for x in glob.glob(R+pat) if 'ext' not in x]; return f'@font-face{{font-family:{name};src:url(file://{sorted(c)[0]});font-weight:{w}}}'
faces='\n'.join([F('IS','@fontsource/instrument-serif/files/*latin-400-normal.woff2'),F('IT','@fontsource/italiana/files/*latin-400-normal.woff2'),F('UN','@fontsource-variable/unbounded/files/*latin-wght-normal.woff2'),F('OU','@fontsource-variable/outfit/files/*latin-wght-normal.woff2'),F('FR','@fontsource-variable/fraunces/files/*latin-wght-normal.woff2'),F('SY','@fontsource/syncopate/files/*latin-700-normal.woff2')])
n=[0]
SZ=640
BOLD=1
def tile(body,Y=140,W=356):
    n[0]+=1; u=f'u{n[0]}'; cx=W/2
    return f'''<svg width="{SZ}" height="{SZ*200/356}" viewBox="0 0 {W} 200" style="border-radius:{SZ*.04}px;display:block"><defs>
    <linearGradient id="{u}w" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#121317"/><stop offset="1" stop-color="#1f2128"/></linearGradient><linearGradient id="{u}f" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#383b45"/><stop offset="1" stop-color="#17181c"/></linearGradient>
    <radialGradient id="{u}g" gradientUnits="userSpaceOnUse" cx="0" cy="0" r="1" gradientTransform="translate({cx} {Y}) scale(170 118)"><stop offset="0" stop-color="#7fb4ff" stop-opacity=".8"/><stop offset=".4" stop-color="#4a7dff" stop-opacity=".28"/><stop offset="1" stop-color="#4a7dff" stop-opacity="0"/></radialGradient>
    <linearGradient id="{u}e" gradientUnits="userSpaceOnUse" x1="{cx-160}" x2="{cx+160}" y1="0" y2="0"><stop offset="0" stop-color="#fff" stop-opacity=".1"/><stop offset=".5" stop-color="#f6faff"/><stop offset="1" stop-color="#fff" stop-opacity=".1"/></linearGradient>
    <linearGradient id="{u}t" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="{Y-86}" y2="{Y}"><stop offset="0" stop-color="#8fa6d6"/><stop offset=".55" stop-color="#dbe7ff"/><stop offset="1" stop-color="#ffffff"/></linearGradient>
    <filter id="{u}r" x="-20%" y="-50%" width="140%" height="200%"><feGaussianBlur stdDeviation="2.2"/></filter><linearGradient id="{u}h" x1="0" x2="1" y1="0" y2="0"><stop offset="0" stop-color="#8fbaff" stop-opacity="0"/><stop offset=".5" stop-color="#cfe2ff"/><stop offset="1" stop-color="#8fbaff" stop-opacity="0"/></linearGradient><clipPath id="{u}c"><rect width="{W}" height="{Y}"/></clipPath></defs>
    <rect width="{W}" height="200" fill="url(#{u}w)"/><rect width="{W}" height="{Y}" fill="url(#{u}g)"/><g clip-path="url(#{u}c)">{body(u,cx,Y)}</g><rect y="{Y}" width="{W}" height="80" fill="url(#{u}f)"/><g opacity=".16" filter="url(#{u}r)" transform="matrix(1 0 0 -.5 0 {Y*1.5})"><g clip-path="url(#{u}c)">{body(u,cx,Y)}</g></g><rect y="{Y-4}" x="{cx-130}" width="260" height="9" fill="url(#{u}h)" filter="url(#{u}r)"/><rect y="{Y-1.2}" width="{W}" height="2.8" fill="url(#{u}e)"/></svg>'''
T=lambda fam,size,wt,ls,txt='Sill',dy=0,lit=True: (lambda u,cx,Y: f'<text x="{cx+ls/2}" y="{Y+dy}" text-anchor="middle" font-family="{fam}" font-size="{size}" font-weight="{wt}" letter-spacing="{ls}" fill="{"url(#"+u+"t)" if lit else "#fff"}">{txt}</text>')
def drawn(u,cx,Y): # own lettering: one stroke weight, tall uprights standing on the ledge
    x=cx-74; s=9
    return f'<g fill="none" stroke="url(#{u}t)" stroke-width="{s}"><path d="M{x+44} {Y-50} C{x+40} {Y-59} {x+30} {Y-62} {x+23} {Y-62} C{x+10} {Y-62} {x+3} {Y-55} {x+3} {Y-47} C{x+3} {Y-27} {x+46} {Y-39} {x+46} {Y-18} C{x+46} {Y-9} {x+38} {Y-3.5} {x+24} {Y-3.5} C{x+13} {Y-3.5} {x+4} {Y-8} {x} {Y-17}"/></g><g fill="url(#{u}t)"><rect x="{x+68}" y="{Y-66}" width="{s}" height="66"/><circle cx="{x+72.5}" cy="{Y-82}" r="6"/><rect x="{x+103}" y="{Y-98}" width="{s}" height="98"/><rect x="{x+138}" y="{Y-98}" width="{s}" height="98"/></g>'

def mark(u,cx,Y): return f'<text x="{cx-1}" y="{Y}" text-anchor="middle" font-family="IS" font-size="130" letter-spacing="1" fill="url(#{u}t)" stroke="url(#{u}t)" stroke-width="1.5" stroke-linejoin="round">Sill</text>'
none=lambda u,cx,Y:''
SZ=640; ban=tile(mark,142).replace('border-radius:25.6px','')
SZ=432; ic=tile(none,122,200).replace(f'height="{SZ*200/356}"','height="432"').replace('border-radius:17.28px','border-radius:97px')
SZ=1068; big=tile(mark,142).replace('border-radius:42.72px','')
from playwright.sync_api import sync_playwright
import sys
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox','--allow-file-access-from-files'])
    for name,svg,w,h in (('banner',ban,640,360),('icon',ic,432,432),('logo',big,1068,600)):
        g=b.new_page(viewport=dict(width=w,height=h)); open('/tmp/ic/x.html','w').write(f'<style>{faces} body{{margin:0;background:transparent}}</style>{svg}'); g.goto('file:///tmp/ic/x.html'); g.wait_for_timeout(400); g.screenshot(path=f'/tmp/ic/{name}.png',omit_background=True)
