"""Drives the real page in Chrome with a stand-in for the TV. Usage: python3 test/run.py OUTDIR"""
import sys, os, urllib.parse, json, base64, io, colorsys
from PIL import Image, ImageDraw, ImageFilter
from playwright.sync_api import sync_playwright
out = sys.argv[1]; os.makedirs(out, exist_ok=True); here = os.path.dirname(os.path.abspath(__file__))
def art(a, b):
    i = Image.new('RGB', (1920, 1080), a); d = ImageDraw.Draw(i)
    for y in range(1080): d.line((0, y, 1920, y), fill=tuple(int(a[k] + (b[k] - a[k]) * y / 1080) for k in range(3)))
    d.ellipse((1150, 180, 1550, 580), fill=tuple(min(255, c + 70) for c in a)); d.polygon([(0, 1080), (700, 520), (1100, 800), (1500, 560), (1920, 900), (1920, 1080)], fill=tuple(c // 2 for c in b))
    f = io.BytesIO(); i.filter(ImageFilter.GaussianBlur(3)).save(f, 'JPEG'); return 'data:image/jpeg;base64,' + base64.b64encode(f.getvalue()).decode()
A = {'small': dict(d=art((90, 90, 90), (20, 20, 20)), tint=-1, w=300), 'art1': dict(w=1920, d=art((40, 60, 130), (90, 40, 80)), tint=0x26346e), 'art2': dict(w=1920, d=art((150, 80, 40), (60, 30, 30)), tint=0x6e3e22)}
apps = [('com.google.android.youtube.tv', 'YouTube'), ('com.nuvio.app', 'Nuvio'), ('com.cbs.ott', 'Paramount+'), ('com.amazon.amazonvideo.livingroom', 'Prime Video'), ('com.netflix.ninja', 'Netflix'), ('org.jellyfin.androidtv', 'Jellyfin'), ('x.long', 'An App With A Very Long Name <b>')] + [(f'x.{i}', f'App {i}') for i in range(18)]
base = dict(front='com.nuvio.app', prev='com.google.android.youtube.tv', apps=[dict(p=p, n=n) for p, n in apps], sleepAt=0, bar=[], twice='close', nap='off', order='mine', used={}, picks={}, last={}, size='full', wake='back', keys={}, pics='new', ok='app', stay='8', skip='mix', theme='show', out='TV speakers', h24=False, service=True,
  now=dict(p='com.nuvio.app', state=3, act=382, pos=1500000, n='Harbor Lights', e='S2:E4 – Low Tide', dur=3643598, art=''),
  shows=[dict(p='com.nuvio.app', n='Harbor Lights', e='Low Tide', s='2', x='4', pos=1500000, dur=3643598, art='art1', u='i:1'), dict(p='com.nuvio.app', n='The Long Desert Road to Somewhere Else', e='Pilot', s='1', x='1', pos=0, dur=0, art='art2', u='i:2'), dict(p='com.nuvio.app', n='Night Desk', e='', s='3', x='7', pos=0, dur=0, art='bad', u='i:3')])
FAKE = """window.CALLS=[];const ST=%s,ART=%s,OV=%s;window.N=new Proxy(((o)=>{for(const k in o){const f=o[k];o[k]=function(...a){if(this!==window.N)throw Error('detached N.'+k);return f(...a)}}return o})({over:()=>OV,state:()=>JSON.stringify(ST),now:()=>JSON.stringify(ST.now),set:(k,v)=>{CALLS.push('set '+k+' '+v);ST[k]=k==='bar'||k==='keys'?JSON.parse(v):v},nap:(k)=>{CALLS.push('nap '+k);ST.nap=k;ST.sleepAt=k==='off'?0:Date.now()+(k==='end'?2000000:k*60000);return true},
picture:(u)=>setTimeout(()=>got('picture',u,ART[u]?{ok:true,w:ART[u].w,tint:ART[u].tint}:{ok:false}),30),banner:(p)=>setTimeout(()=>got('banner',p,{ok:!/x\\.[13579]$/.test(p),w:416,tint:-1}),30),icon:(p)=>setTimeout(()=>got('icon',p,p==='x.1'?{ok:false}:{ok:true,mono:false,tint:-1}),30)}),{get:(t,k)=>t[k]||function(...a){if(this!==window.N)throw Error('detached N.'+k);CALLS.push([k,...a].join(' '));return true}});"""
bad = []
with sync_playwright() as p:
    b = p.chromium.launch(executable_path='/usr/bin/google-chrome', args=['--no-sandbox'])
    def page(over=True, check=True, **kw):
        g = b.new_context(viewport=dict(width=960, height=540), device_scale_factor=2, is_mobile=True).new_page() # measures the page like a TV does
        g.on('pageerror', lambda e: bad.append('ERROR ' + str(e))); g.on('console', lambda m: bad.append('CONSOLE ' + m.text) if m.type == 'error' else None)
        def pic(r):
            u = urllib.parse.urlparse(r.request.url); i = urllib.parse.parse_qs(u.query)['id'][0]
            r.fulfill(content_type='image/jpeg', body=base64.b64decode(A.get(i, A['art2'])['d'].split(',')[1]))
        g.route('https://launcher.invalid/**', pic)
        g.add_init_script(FAKE % (json.dumps({**base, **kw}), json.dumps(A), json.dumps(over)))
        g.goto('file://' + (sys.argv[2] if len(sys.argv) > 2 else here + '/../assets') + '/index.html'); g.wait_for_timeout(200)
        if over: g.evaluate("u=>{document.documentElement.style.background='url('+u+') center/cover'}", A['art2']['d']); g.evaluate('show({...JSON.parse(N.state()),t:Date.now()})')
        g.wait_for_timeout(700)
        r = g.evaluate("(()=>{const r=document.querySelector('#bar').getBoundingClientRect();return [r.left,r.right,r.bottom].map(Math.round)})()")
        if check and r != [60, 900, 507]: bad.append(f'bar is in the wrong place: {r}')
        gap = g.evaluate("(()=>{const a=document.querySelector('.app.on span'),p=document.querySelector('#pill').children[2];return a?Math.round((p.getBoundingClientRect().right-a.getBoundingClientRect().right)/.75):26})()")
        if check and gap != 26: bad.append(f'pill does not fit its name: {gap}')
        return g
    def keys(g, *k):
        for x in k: g.evaluate('k=>key(k)', x); g.wait_for_timeout(40)
        g.wait_for_timeout(420)
    shot = lambda g, n: g.screenshot(path=f'{out}/{n}.png')
    calls = lambda g: g.evaluate('CALLS.splice(0).filter(c=>c!=="ready"&&!c.startsWith("log ")&&!c.startsWith("learn ")&&c!=="refresh")')
    def eq(a, want, w):
        if a != want: bad.append(f'{w}: got {a}, wanted {want}')
    hidden = lambda g: g.evaluate("document.querySelector('#low').getBoundingClientRect().top") >= 540
    again = lambda g: (g.evaluate("show({...JSON.parse(N.state()),t:Date.now()})"), g.wait_for_timeout(500), calls(g))
    T = lambda g, q: g.evaluate("q=>document.querySelector(q).textContent", q)
    Y = 'com.google.android.youtube.tv'; six = [a[0] for a in apps[:6]]
    g = page(); shot(g, '1-bar'); calls(g)
    keys(g, 'right'); keys(g, 'ok'); eq(calls(g), ['open com.cbs.ott', 'leaving', 'gone'], 'open app'); eq(hidden(g), True, 'hidden after open')
    again(g); keys(g, 'ok'); eq(calls(g), ['leaving', 'gone'], 'OK on the app you are in')
    again(g); keys(g, 'home'); eq(calls(g), ['leaving', 'gone'], 'second Home closes')
    again(g); keys(g, 'back'); g.evaluate('leave();show(JSON.parse(N.state()))'); g.wait_for_timeout(700); eq(hidden(g), False, 'reopened while closing'); calls(g)
    # 1 closes by itself
    g.wait_for_timeout(8000); eq(calls(g), ['leaving', 'gone'], 'left alone'); again(g); g.wait_for_timeout(5000); keys(g, 'right'); g.wait_for_timeout(4500); eq(calls(g), [], 'a press keeps it open')
    again(g); g.evaluate('away()'); g.wait_for_timeout(300); eq(hidden(g), True, 'screen off')
    # Up has controls only, no shows
    again(g); keys(g, 'up'); shot(g, '2-list'); eq(g.evaluate('rows().map(r=>r.n)'), ['Sound', 'Sleep timer', 'Settings'], 'Up'); keys(g, 'ok'); eq(calls(g), ['sound', 'leaving', 'gone'], 'Up, OK')
    # 9, 10 timer
    again(g); keys(g, 'up', 'down', 'ok', 'ok', 'ok', 'ok', 'ok'); eq(calls(g), ['nap 15', 'nap 30', 'nap 60', 'nap 90', 'nap end'], 'timer choices'); eq(g.evaluate("rows()[1].r"), 'End of episode', 'end'); shot(g, '3-end'); keys(g, 'ok'); eq(calls(g), ['nap off'], 'timer off')
    keys(g, 'home', 'home'); calls(g); again(g); g.evaluate('warn()'); g.wait_for_timeout(500); shot(g, '4-warning'); keys(g, 'ok'); eq(calls(g), ['extend'], 'add time'); eq('15 minutes added' in T(g, '#msg'), True, 'thanks'); g.wait_for_timeout(1500); eq(calls(g), ['leaving', 'gone'], 'warning leaves')
    again(g); eq(g.evaluate("document.querySelector('#bar').classList.contains('warn')"), False, 'warning cleared'); g.evaluate('warn()'); keys(g, 'back'); eq(calls(g), ['leaving', 'gone'], 'dismiss warning')
    # settings
    again(g); keys(g, 'up', 'down', 'down', 'ok'); shot(g, '5-settings'); keys(g, 'down', 'ok', 'down', 'down', 'down', 'down', 'ok'); eq(calls(g), ['set order used', 'set twice swap'], 'settings'); keys(g, 'home', 'home'); eq(calls(g), ['swap', 'leaving', 'gone'], 'twice swaps')
    for n, call in ((12, 'tv'), (13, 'google')):
        g = page(); keys(g, 'up', 'down', 'down', 'ok'); calls(g); keys(g, *['down'] * n, 'ok'); eq(calls(g), [call, 'leaving', 'gone'], call)
    # 4, 11 all apps
    g = page(bar=six); keys(g, *['right'] * 7, 'ok'); shot(g, '6-apps'); eq(g.evaluate('grid.slice(0,6)'), six, 'bar apps first'); eq(g.evaluate('grid.slice(6).map(nameOf)'), sorted([n for _, n in apps[6:]], key=str.lower), 'then A to Z')
    calls(g); keys(g, 'down', 'right', 'right', 'hold'); eq((calls(g), T(g, '.note')), ([], 'The bar is full. Take one off first.'), 'full'); shot(g, '7-full'); keys(g, 'up'); eq(T(g, '.note')[:7], 'Hold OK', 'note goes')
    keys(g, 'hold'); eq(g.evaluate('st.bar.length'), 5, 'take off'); keys(g, *['down'] * 9); eq(g.evaluate('mode'), 'bar', 'past the last row')
    g = page(bar=['com.nuvio.app']); keys(g, 'right', 'ok', 'hold'); eq((g.evaluate('st.bar'), T(g, '.note')), (['com.nuvio.app'], 'Keep at least one app on the bar.'), 'last one stays')
    # 5 an app that is not on the bar, 15 moving
    g = page(now={}, front='x.3'); shot(g, '8-visitor'); eq(g.evaluate('barApps()[at]'), 'x.3', 'current app shown'); eq(g.evaluate('pinned().length'), 4, 'not kept')
    g = page(); keys(g, 'hold', 'left'); shot(g, '9-moving'); eq(g.evaluate('st.bar.slice(0,2)'), ['com.nuvio.app', Y], 'moved'); keys(g, 'left', 'right', 'right', 'right', 'right', 'right', 'ok'); eq(g.evaluate('[st.bar.indexOf("com.nuvio.app"),mode]'), [3, 'bar'], 'moved to the end')
    # 16 most used, 17 look before you switch, 8 paused, 6 highlight after loading
    g = page(order='used', used={'com.cbs.ott': 9, 'com.nuvio.app': 3}); eq(g.evaluate('barApps().slice(0,3)'), ['com.cbs.ott', 'com.nuvio.app', Y], 'most used')
    bl = lambda g: g.evaluate("getComputedStyle(document.querySelector('#now')).display"); pr = lambda g: g.evaluate("document.querySelector('#prog').style.transform")
    vid = dict(p=Y, state=3, pos=100000, n='A Video', e='Channel', dur=900000); nuv = dict(p='com.nuvio.app', state=2, pos=1000, n='A Show', e='', dur=3600000)
    g = page(front=Y, prev='com.nuvio.app', now=vid); eq((T(g, '#now b'), bl(g)), ('A Video', 'block'), 'own title'); keys(g, 'right'); shot(g, '9b-look'); eq((bl(g), pr(g)), ('none', 'scaleX(0)'), 'blank for an app that plays nothing'); keys(g, 'left'); eq((T(g, '#now b'), bl(g)), ('A Video', 'block'), 'look back')
    g = page(front='com.nuvio.app', now=vid); eq(bl(g), 'none', 'not the other app'); keys(g, 'left'); eq((bl(g), T(g, '#now b')), ('block', 'A Video'), 'on YouTube'); keys(g, *['right'] * 5); eq(bl(g), 'none', 'All apps is blank')
    g = page(front=Y, now={**vid, 'all': {Y: vid, 'com.nuvio.app': nuv}}); keys(g, 'right'); eq((T(g, '#now b'), T(g, '#now p')), ('A Show', 'Paused · 1 hr left'), 'each app its own'); keys(g, 'right'); eq(bl(g), 'none', 'and blank again')
    g = page(front=Y, now={**vid, 'all': {}}, size='small', check=False); a = T(g, '#slim p'); keys(g, 'right'); eq((a, ':' in T(g, '#slim p')), ('13 min left', True), 'small bar shows the time instead')
    g = page(now={**base['now'], 'state': 2}); eq(T(g, '#now p'), 'Paused · 36 min left', 'paused'); shot(g, '9c-paused')
    g = page(False, now={}, shows=[], apps=[]); g.evaluate("([a,s])=>{const q=JSON.parse;JSON.parse=(x)=>{const v=q(x);return v&&v.twice?{...v,apps:a,shows:s}:v};fresh()}", [base['apps'], base['shows']]); g.wait_for_timeout(400); eq(g.evaluate('barApps()[at]'), 'com.nuvio.app', 'highlight after loading')
    # playback controls
    g = page(); calls(g); keys(g, 'down'); shot(g, 'p1-controls'); eq((g.evaluate("getComputedStyle(document.querySelector('#side')).opacity"), T(g, '#p3'), g.evaluate("document.querySelector('.app.on').getAttribute('aria-label')")), ('0', g.evaluate('stamp(pos())'), 'Pause'), 'controls'); eq(g.evaluate("(()=>{const r=[...document.querySelectorAll('.ctl')][1].getBoundingClientRect();return [Math.round(r.left+r.width/2),document.querySelector('#bar').classList.contains('sub')]})()"), [480, False], 'pause in the very middle, and nothing grows'); eq(T(g, '#p2')[:8], 'Ends at ', 'ends at')
    keys(g, 'ok'); eq((calls(g), g.evaluate("document.querySelector('.app.on').getAttribute('aria-label')"), T(g, '#p2')), (['control toggle'], 'Play', 'Paused'), 'pause'); keys(g, 'ok', 'left', 'ok'); eq(calls(g), ['control toggle', 'control back'], 'back 10'); eq(1488000 < g.evaluate('pos()') < 1496000, True, 'jumps at once')
    keys(g, 'right', 'right', 'ok', 'right', 'ok'); eq(calls(g), ['control forward', 'control forward'], 'forward is the last one'); eq(g.evaluate('controls().map(c=>c.id)'), ['back', 'toggle', 'forward'], 'just three'); keys(g, 'down'); eq(g.evaluate('[mode,onLine].join()'), 'play,true', 'down to the timeline'); keys(g, 'down'); eq(g.evaluate('[mode,onLine].join()'), 'play,true', 'nothing below'); keys(g, 'up'); eq(g.evaluate('[mode,onLine].join()'), 'play,false', 'up to the buttons'); keys(g, 'up', 'up+', 'up+'); eq(g.evaluate('mode'), 'bar', 'up again closes, and holding it opens nothing'); shot(g, 'p2-after')
    eq(g.evaluate("[...document.querySelectorAll('.ctl text')].map(e=>e.textContent)"), [], 'bar has no controls')
    for k in ('15', '30', 'mix'):
        g = page(skip=k); keys(g, 'down', 'left'); shot(g, 'p4-' + k); eq(g.evaluate("[...document.querySelectorAll('.ctl')].map(e=>e.textContent).join()"), {'15': '15,,15', '30': '30,,30', 'mix': '10,,30'}[k], 'only the numbers'); xs = "[...document.querySelectorAll('.ctl')].map(e=>e._t).join()"; a = g.evaluate(xs); keys(g, 'right', 'right'); eq(g.evaluate(xs), a, 'nothing moves')
    g = page(theme='light', skip='15'); keys(g, 'down', 'right'); shot(g, 'p5-light'); keys(g, 'back'); eq(g.evaluate("widths.every(w=>w>0)"), True, 'names measured again')
    g = page(now=dict(p=Y, state=3, act=6, pos=-1, dur=0, n='Live', e='')); keys(g, 'down'); eq(g.evaluate('controls().map(c=>c.id)'), ['toggle'], 'live has only pause'); shot(g, 'p3-live'); g = page(now={}); keys(g, 'down'); eq(g.evaluate('mode'), 'bar', 'nothing to control')
    # scrubbing
    tap = lambda g, *k: [(g.evaluate('k=>key(k)', x), g.wait_for_timeout(230)) for x in k]
    g = page(skip='15'); keys(g, 'down', 'down+', 'down+'); eq(g.evaluate('[mode,onLine].join()'), 'play,false', 'holding Down stops at the buttons'); keys(g, 'down'); calls(g); shot(g, 's1-line'); p0 = g.evaluate('pos()'); eq(g.evaluate("document.querySelector('#pill').classList.contains('on')"), False, 'buttons let go')
    tap(g, 'right', 'right'); eq(round(g.evaluate('aim') - p0, -3) in (30000, 31000), True, 'two taps'); shot(g, 's2-aim'); eq((calls(g), T(g, '#aim') == T(g, '#p3')), ([], True), 'not yet'); g.wait_for_timeout(1000); c = calls(g); eq((len(c), c[0][:5], g.evaluate('aim')), (1, 'seek ', None), 'lands by itself'); eq(28000 < g.evaluate('pos()') - p0 < 34000, True, 'and is there')
    p0 = g.evaluate('pos()')
    for _ in range(25): g.evaluate("key('right+')"); g.wait_for_timeout(100)
    a = g.evaluate('aim'); eq(a - p0 > 600000, True, 'holding goes faster'); shot(g, 's3-far'); keys(g, 'ok'); c = calls(g); eq(c, ['seek ' + str(round(a))], 'OK goes there'); g.wait_for_timeout(1000); eq(calls(g), [], 'only once')
    for _ in range(60): g.evaluate("key('right+')"); g.wait_for_timeout(20)
    eq(g.evaluate('aim'), 3643598 - 3000, 'never past the end'); shot(g, 's4-end'); keys(g, 'back'); eq((g.evaluate('[aim,mode,onLine].join()'), calls(g)), (',play,true', []), 'back cancels'); g.wait_for_timeout(1000); eq(calls(g), [], 'really')
    for _ in range(80): g.evaluate("key('left+')"); g.wait_for_timeout(20)
    eq(g.evaluate('aim'), 0, 'nor before the start'); shot(g, 's5-start'); keys(g, 'back', 'ok'); eq(calls(g), ['control toggle'], 'OK pauses when not moving'); keys(g, 'up', 'up+', 'up+'); eq(g.evaluate("[mode,onLine,document.querySelector('.app.on').getAttribute('aria-label')].join()"), 'play,false,Play', 'up to the buttons, and holding it stops there')
    keys(g, 'down'); tap(g, 'left'); keys(g, 'home'); eq(g.evaluate('[mode,onLine].join()'), 'bar,false', 'home'); g.wait_for_timeout(900); eq(calls(g), [], 'home forgets it')
    g = page(theme='light'); keys(g, 'down', 'down'); tap(g, 'left'); shot(g, 's6-light'); g = page(now=dict(p=Y, state=3, act=6, pos=-1, dur=0, n='Live', e='')); keys(g, 'down', 'down'); eq(g.evaluate('[mode,onLine].join()'), 'play,false', 'live has no timeline'); keys(g, 'up'); eq(g.evaluate('mode'), 'bar', 'and closes'); g = page(); keys(g, 'right', 'right+', 'right+'); eq(g.evaluate('at'), g.evaluate('barApps().length') - 1 if g.evaluate('barApps().length') < 5 else g.evaluate('at'), 'holding still moves along the bar')
    # remote buttons
    g = page(); keys(g, 'up', 'down', 'down', 'ok', *['down'] * 9, 'ok'); shot(g, 'k1-empty'); eq((g.evaluate('mode'), g.evaluate('learning')), ('keys', True), 'listening'); keys(g, 'ok', 'down', 'up'); calls(g)
    g.evaluate("learned(297,'KEYCODE_FEATURED_APP_1')"); g.evaluate("learned(174,'KEYCODE_BOOKMARK')"); keys(g, 'down', 'ok'); eq(T(g, '.note'), 'What should App button 1 do?', 'ask'); shot(g, 'k2-choose'); keys(g, 'down', 'down', 'right', 'ok'); eq(g.evaluate("st.keys['297']") != '', True, 'assigned'); keys(g, 'up', 'ok', 'right', 'ok'); eq(g.evaluate("st.keys['174']"), '#back', 'a job'); shot(g, 'k3-list')
    keys(g, 'back'); eq((g.evaluate('mode'), g.evaluate('learning'), T(g, '.row.sel .n')), ('settings', False, 'Remote buttons'), 'back to settings'); keys(g, *['down'] * 6); shot(g, 'k4-settings-end'); eq(T(g, '.row.sel .n'), 'Update Sill', 'settings scroll')
    keys(g, 'home', 'home'); again(g); keys(g, 'right', 'right', 'right', 'ok'); eq(T(g, '.note')[:7], 'Hold OK', 'all apps is itself again')
    # how long the bar stays, and how far a skip goes
    g = page(); keys(g, 'up', 'down', 'down', 'ok', *['down'] * 4); calls(g); keys(g, 'ok'); eq(T(g, '.row.sel .r'), '15 seconds', 'stay'); keys(g, 'ok'); shot(g, 't1-stay'); eq(calls(g), ['set stay 15', 'set stay 0'], 'stay saved'); keys(g, 'home'); g.wait_for_timeout(16500); eq(calls(g), [], 'stays until closed'); g.evaluate('warn()'); g.wait_for_timeout(20500); eq(calls(g), ['leaving', 'gone'], 'the warning still leaves')
    g = page(stay='5'); calls(g); g.wait_for_timeout(5000); eq(calls(g), ['leaving', 'gone'], '5 seconds')
    g = page(); keys(g, 'up', 'down', 'down', 'ok', *['down'] * 8); calls(g); keys(g, 'ok', 'ok'); shot(g, 't2-skip'); eq((calls(g), T(g, '.row.sel .r')), (['set skip 10', 'set skip 15'], '15 seconds each way'), 'skip'); keys(g, 'home', 'down', 'left'); eq(g.evaluate("document.querySelector('.app.on').getAttribute('aria-label')"), 'Back 15 seconds', 'skip label'); p0 = g.evaluate('pos()'); keys(g, 'ok'); eq(-15000 <= g.evaluate('pos()') - p0 <= -14000, True, 'skips 15'); eq(g.evaluate("JOBS['#forward']"), 'Forward 15 sec', 'remote button label')
    # cards
    deck = [dict(p='com.nuvio.app', n='Harbor Lights', e='', pos=1500000, dur=3643598, art='art1'), dict(p=Y, n='A Long Video About The Desert And Its Many Roads', pos=300000, dur=900000, art='art2'), dict(p='x.3')]
    g = page(); calls(g); g.evaluate('d=>cards(d)', deck); g.wait_for_timeout(500); shot(g, 'c1-cards'); eq(g.evaluate("(()=>{const r=document.querySelector('.card.on .art').getBoundingClientRect(),v=document.querySelector('.veil').getBoundingClientRect();return [r.left,r.top,r.width,v.width,v.height].map(Math.round)})()"), [315, 170, 330, 960, 540], 'cards in the middle'); eq(hidden(g), True, 'bar makes way'); keys(g, 'ok'); eq(calls(g), ['goTo ' + Y, 'leaving', 'gone'], 'card opens'); eq(g.evaluate("getComputedStyle(document.querySelector('#cards')).opacity"), '0', 'cards gone')
    again(g); eq(hidden(g), False, 'bar returns'); g.evaluate('d=>cards(d)', deck); keys(g, 'right', 'right'); g.wait_for_timeout(300); shot(g, 'c2-last'); keys(g, 'left', 'left', 'ok'); eq(calls(g), ['leaving', 'gone'], 'the app you are in'); again(g); g.evaluate('d=>cards(d)', deck[:2]); keys(g, 'home'); eq(calls(g), ['leaving', 'gone'], 'home closes cards')
    # turning on
    g = page(); keys(g, 'back'); calls(g); g.evaluate("d=>{show(JSON.parse(N.state()));wake(d)}", deck[0]); g.wait_for_timeout(500); shot(g, 'w1-wake'); eq(g.evaluate("getComputedStyle(document.querySelector('#dim')).opacity"), '0', 'no dimming'); keys(g, 'ok'); eq(calls(g), ['keep', 'leaving', 'gone'], 'keep watching'); again(g); eq(T(g, '#now b'), 'Harbor Lights', 'normal again')
    # small bar
    def fits(g):
        r = g.evaluate("(()=>{const q=s=>document.querySelector(s).getBoundingClientRect(),s=q('#slim'),a=[...document.querySelectorAll('.app')].pop().firstChild.getBoundingClientRect(),t=q('#slim p');return [s.left+s.right,Math.round(s.bottom),t.left-a.right>2,s.right-t.right>8]})()")
        eq([round(r[0]), *r[1:]], [960, 507, True, True], 'small bar fits')
    g = page(size='small', check=False); shot(g, 's1-small'); fits(g); keys(g, 'right'); fits(g); keys(g, 'up'); shot(g, 's2-small-list'); eq(hidden(g), False, 'the list uses the full bar'); keys(g, 'back'); eq(hidden(g), True, 'and gives way'); fits(g); keys(g, 'hold'); shot(g, 's3-small-move'); keys(g, 'ok', 'back'); eq(g.evaluate("document.querySelector('#slim').getBoundingClientRect().top>=540"), True, 'small bar leaves')
    g = page(size='small', check=False, now={}, front='x.3', bar=six); fits(g); shot(g, 's4-small-seven')
    g = page(now={}, sleepAt=0, front='x.1', prev=''); shot(g, '9-no-session'); calls(g); keys(g, 'home'); eq(calls(g), ['leaving', 'gone'], 'home with nothing before')
    g = page(now=dict(p='com.google.android.youtube.tv', state=3, pos=1199224, n='Greatest Debates of the Year, A Very Long Compilation Title', e='Channel', dur=5163221), front='com.google.android.youtube.tv', bar=[a[0] for a in apps[:6]]); shot(g, '10-long')
    g = page(False, now={}); shot(g, '11-idle'); keys(g, 'home', 'back'); eq(calls(g), [], 'home and back do nothing on the home page'); eq(T(g, '.app.on span'), 'Nuvio', 'same name everywhere'); keys(g, 'ok'); eq(calls(g), ['open com.nuvio.app'], 'OK opens Nuvio, not a show'); keys(g, 'up'); shot(g, '12-idle-list')
    pick = lambda p, n, a, **k: dict(p=p, n=n, e='', s='', x='', pos=0, dur=0, art=a, pick=True, wide=True, u='i:' + p, **k)
    P = {Y: pick(Y, 'I Drove Every Desert Road In The Country And This Is What I Found', 'art2'), 'com.cbs.ott': pick('com.cbs.ott', 'Final Twist', 'art1')}
    on = "document.querySelector('.art.on')?.src.split('=')[1]"
    g = page(False, now={}, picks=P); g.wait_for_timeout(400); eq((T(g, '#next b'), g.evaluate(on)), ('Harbor Lights', 'art1'), 'starts on the show'); keys(g, 'left'); g.wait_for_timeout(500); shot(g, 'h1-youtube'); eq((T(g, '#next b')[:7], T(g, '#next p'), g.evaluate(on)), ('I Drove', 'On YouTube', 'art2'), 'YouTube has its own'); calls(g)
    keys(g, 'ok'); eq(calls(g), ['open ' + Y], 'OK opens the app, not a suggestion')
    keys(g, 'up', 'down', 'down', 'ok', *['down'] * 7); shot(g, 'h5-settings'); keys(g, 'ok'); eq(calls(g), ['set ok all'], 'OK setting'); keys(g, 'home', 'ok'); eq(calls(g), ['play i:' + Y], 'plays whatever is shown')
    keys(g, 'up', 'down', 'down', 'ok', *['down'] * 7, 'ok', 'home', 'right', 'ok'); eq(calls(g), ['set ok app', 'open com.nuvio.app'], 'back to opening the app'); keys(g, 'up', 'down', 'down', 'ok', *['down'] * 6, 'ok', 'ok', 'ok'); eq(calls(g), ['set pics last', 'set pics same', 'set pics off'], 'pictures'); keys(g, 'home'); g.wait_for_timeout(500); shot(g, 'h6-off'); eq((g.evaluate(on), g.evaluate("getComputedStyle(document.querySelector('#next')).opacity")), (None, '0'), 'pictures off'); keys(g, 'left')
    g.evaluate("N.set('pics','new');fresh()"); g.wait_for_timeout(700)
    keys(g, 'right', 'right'); g.wait_for_timeout(500); shot(g, 'h2-paramount'); eq(T(g, '#next p'), 'On Paramount+', 'Paramount+'); keys(g, 'right'); g.wait_for_timeout(500); shot(g, 'h3-plain'); eq((T(g, '#next b'), g.evaluate("document.querySelector('#plain').classList.contains('on')")), ('Prime Video', True), 'an app that shares nothing'); keys(g, 'right'); g.wait_for_timeout(500); shot(g, 'h4-all')
    keys(g, *['left', 'right', 'left', 'left', 'right', 'left', 'left', 'right'] * 3, 'left', 'left', 'left', 'left', 'right'); g.wait_for_timeout(600); eq((T(g, '#next b'), g.evaluate(on), g.evaluate("document.querySelectorAll('.art.on').length")), ('Harbor Lights', 'art1', 1), 'settles after fast scrolling')
    # what you watched last
    L = {Y: dict(p=Y, n='Greatest Debates Compilation', e='Channel', pos=1200000, dur=5163221, state=2, art='art1')}
    g = page(False, now={}, picks=P, last=L, pics='last'); keys(g, 'left'); g.wait_for_timeout(500); shot(g, 'h7-last'); eq((T(g, '#next b'), T(g, '#next p'), g.evaluate(on)), ('Greatest Debates Compilation', 'Channel  ·  1 hr 6 min left  ·  On YouTube', 'art1'), 'last watched'); keys(g, 'right'); g.wait_for_timeout(400); eq(g.evaluate("document.querySelector('#stage').classList.contains('quiet')"), False, 'Nuvio keeps its big title')
    r = page(False, now={}, picks=P); keys(r, 'left'); r.wait_for_timeout(400); fit2 = r.evaluate("(()=>{const n=document.querySelector('#next').getBoundingClientRect(),l=document.querySelector('#low').getBoundingClientRect();return [n.height>70,l.top-n.bottom>4]})()"); eq(fit2, [True, True], 'title sits just above the bar')
    # themes and long titles
    TT = dict(p=Y, state=3, act=382, pos=1199224, dur=2900000, n='The Greatest Tornado Chase Of All Time: 12 Tornadoes In One Day Across Three States', e='Channel')
    whole = "(()=>{const b=document.querySelector('#now b'),r=document.querySelector('#side').getBoundingClientRect(),a=document.querySelectorAll('.app'),l=a[a.length-1].firstChild.getBoundingClientRect(),n=document.querySelector('#now').getBoundingClientRect();return [b.scrollHeight<=b.clientHeight+1,b.scrollWidth<=b.clientWidth+1,n.left>l.right+4,n.top>=429&&n.bottom<=507]})()"
    g = page(front=Y, now=TT); shot(g, 'y1-long'); eq((g.evaluate(whole), g.evaluate("document.querySelector('#now').classList.contains('two')")), ([True] * 4, True), 'long title is whole'); keys(g, 'right'); eq(g.evaluate("getComputedStyle(document.querySelector('#now')).display"), 'none', 'gone on another app'); keys(g, 'left', 'down'); shot(g, 'y2-long-play')
    g = page(front=Y, now={**TT, 'n': 'The Greatest Tornado Chase Of All Time (Full Documentary)'}); shot(g, 'y1b-photo'); eq(g.evaluate(whole), [True] * 4, 'the title from the photo')
    g = page(front=Y, now={**TT, 'n': 'Endless ' * 40}, bar=six); eq((g.evaluate(whole), T(g, '#now b')[-1]), ([True] * 4, '…'), 'endless title'); shot(g, 'y1c-endless')
    g = page(front=Y, now={**TT, 'n': 'Short Title'}, bar=six); eq(g.evaluate("document.querySelector('#now').className"), '', 'short titles stay on one line'); keys(g, 'up', 'down', 'down', 'ok', 'down', 'down', 'down'); calls(g); keys(g, 'ok', 'ok', 'ok'); eq(calls(g), ['set theme app', 'set theme dark', 'set theme light'], 'theme'); shot(g, 'y3-light-settings'); keys(g, 'home'); shot(g, 'y4-light'); keys(g, 'down'); shot(g, 'y5-light-play'); keys(g, 'up', 'right', 'right', 'right', 'right', 'right', 'right', 'ok'); shot(g, 'y6-light-apps')
    g = page(front=Y, now=TT, theme='dark'); shot(g, 'y7-dark'); g = page(front='com.cbs.ott', theme='app', now={}); shot(g, 'y8-app'); g.evaluate("icons['com.cbs.ott']={ok:true,tint:0x1a4a9a};draw()"); eq(g.evaluate("document.querySelector('#low').style.background.includes('26, 71, 147')"), True, 'app color'); g = page(size='small', check=False, theme='light'); shot(g, 'y9-light-small'); g = page(False, now={}, picks=P, theme='light'); shot(g, 'y10-light-home')
    # YouTube's title is as big as the others, and never cut or over the bar
    Y2 = 'com.google.android.youtube.tv'
    w = Image.new('RGB', (1280, 720), (240, 200, 40)); d = ImageDraw.Draw(w)
    from PIL import ImageFont
    f = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', 120); d.text((60, 120), 'INSANE', font=f, fill='white'); d.text((60, 330), 'TORNADO', font=f, fill='red'); d.text((60, 520), 'CHASE!!', font=f, fill='white')
    io_ = io.BytesIO(); w.save(io_, 'JPEG'); A['ytimg'] = dict(w=1280, tint=0x806020, d='data:image/jpeg;base64,' + base64.b64encode(io_.getvalue()).decode())
    for i, (t, size) in enumerate((('Anbernic RG47G1 Review', '84px'), ("Last Year's Best Games, Ranked By Us", '58px'), ('The Greatest Tornado Chase Of All Time: 12 Tornadoes In One Day Across Three States And More of 100', '46px'))):
        g = page(False, now={}, picks={Y2: dict(p=Y2, n=t, e='Channel', s='', x='', pos=0, dur=0, art='ytimg', pick=True)}); keys(g, 'left'); g.wait_for_timeout(500); shot(g, f'z{i}')
        eq(g.evaluate("(()=>{const b=document.querySelector('#next b'),r=document.querySelector('#next').getBoundingClientRect();return [getComputedStyle(b).fontSize,b.scrollHeight<=b.clientHeight+6,r.bottom<=425]})()"), [size, True, True], 'big YouTube title ' + str(i))
    # the glowing edge and the glow behind apps with no picture
    edge = "['#sheet','#low','#slim'].map(q=>getComputedStyle(document.querySelector(q),'::after').opacity).join()"
    g = page(front=Y); shot(g, 'e1-bar'); eq(g.evaluate(edge), '1,1,1', 'edge'); keys(g, 'up'); shot(g, 'e2-up'); eq(g.evaluate(edge), '1,0,1', 'edge moves to the open panel'); keys(g, 'down', 'down'); shot(g, 'e3-play')
    g = page(front=Y, theme='light'); eq(g.evaluate(edge), '0,0,0', 'no edge on light'); shot(g, 'e4-light'); g = page(front=Y, theme='dark'); shot(g, 'e5-dark'); g = page(size='small', check=False); shot(g, 'e6-small')
    g = page(False, now={}, shows=[], picks={})
    for i, t in enumerate((0x701010, 0x103070, 0x107040, -1)):
        g.evaluate("t=>{icons['com.google.android.youtube.tv']={ok:true,tint:t};heroApp='com.google.android.youtube.tv';at=0;draw()}", t); g.wait_for_timeout(500); shot(g, f'e7-glow{i}')
        eq(g.evaluate("document.querySelector('#plain').classList.contains('on')&&/radial/.test(document.querySelector('#plain').style.background)"), True, 'glow ' + str(i))
    # updating
    r = lambda g: T(g, '.row.sel .r'); up = lambda g, v: (g.evaluate('v=>updated(v)', v), g.wait_for_timeout(300))
    g = page(ver='0.9.4'); keys(g, 'up', 'down', 'down', 'ok', *['down'] * 14); eq(r(g), 'You have 0.9.4', 'version'); calls(g); keys(g, 'ok', 'ok'); eq((calls(g), r(g)), (['check'], 'Checking'), 'checks once'); up(g, 'same'); eq(r(g), '0.9.4 is the newest', 'newest')
    keys(g, 'ok'); up(g, 'offline'); eq(r(g), "Couldn't reach GitHub", 'offline'); keys(g, 'ok'); up(g, 'new 1.0'); shot(g, 'u1-new'); eq(r(g), 'Install 1.0', 'found'); calls(g); keys(g, 'ok', 'ok'); eq((calls(g), r(g)), (['update'], 'Downloading'), 'gets it once'); up(g, 'installing'); eq(r(g), 'Installing', 'installing'); up(g, 'failed'); eq(r(g), "Didn't work. Try again.", 'failed'); up(g, 'ask'); g.wait_for_timeout(400); eq(calls(g), ['leaving', 'gone'], "out of the way for Android's question")
    # weather
    sk = lambda **k: dict(zip='10001', place='New York', t=41, code=0, day=True, at=int(__import__('time').time() * 1000), **{}) | k
    seesky = lambda g: (g.evaluate("getComputedStyle(document.querySelector('#sky')).display"), T(g, '#sky'))
    for i, (c, d, ic) in enumerate(((0, True, 'sun'), (1, False, 'moon'), (2, True, 'part'), (3, True, 'cloud'), (45, True, 'fog'), (61, True, 'rain'), (80, True, 'rain'), (73, True, 'snow'), (86, False, 'snow'), (95, True, 'storm'))):
        g = page(False, now={}, picks=P, sky=sk(code=c, day=d, t=41 - i * 6)) if i in (0, 1, 2, 4, 5, 7, 9) else g; eq(g.evaluate('([c,d])=>skyIcon(c,d)', [c, d]), ic, f'code {c}')
        if i in (0, 1, 2, 4, 5, 7, 9): shot(g, f'q{i}'); eq(seesky(g), ('flex', f'{41 - i * 6}°'), 'temperature')
    g = page(front=Y, sky=sk()); eq(seesky(g)[0], 'none', 'not over a show'); g = page(False, now={}, picks=P, sky=sk(at=1)); eq(seesky(g)[0], 'none', 'not when it is old'); g = page(False, now={}, picks=P); eq(seesky(g)[0], 'none', 'off to begin with')
    g = page(False, now={}, picks=P, size='small', check=False, sky=sk()); shot(g, 'q-small'); eq(T(g, '#slim p')[:3], '41°', 'small bar too')
    g = page(front=Y); keys(g, 'up', 'down', 'down', 'ok', *['down'] * 11); eq(T(g, '.row.sel .n') + T(g, '.row.sel .r'), 'WeatherOff', 'weather row'); calls(g); keys(g, 'ok'); shot(g, 'q-zip'); keys(g, 'up', 'ok', 'down', 'ok', 'ok', 'ok', 'up', 'up', 'right'); shot(g, 'q-zip2'); eq(calls(g), [], 'nothing sent yet'); keys(g, 'ok', 'ok'); eq(calls(g), ['weather 19002'], 'asks once')
    g.evaluate("sky('none',{})"); g.wait_for_timeout(300); eq((T(g, '.note'), g.evaluate('mode')), ('No town found for that zip code', 'zip'), 'not found'); keys(g, 'ok'); calls(g); g.evaluate("sky('offline',{})"); g.wait_for_timeout(300); eq('reach' in T(g, '.note'), True, 'offline'); keys(g, 'ok'); g.evaluate("s=>sky('',s)", sk()); g.wait_for_timeout(300); eq((g.evaluate('mode'), T(g, '.row.sel .r')), ('settings', 'New York'), 'found')
    calls(g); keys(g, 'ok', *['right'] * 9); shot(g, 'q-zip3'); keys(g, 'ok'); eq((calls(g), T(g, '.row.sel .r')), (['weather '], 'Off'), 'turned off'); keys(g, 'ok', 'back'); eq(g.evaluate('mode'), 'settings', 'back')
    # All apps on the home page
    g = page(False, now={}, picks=P); keys(g, 'right', 'right', 'right'); g.wait_for_timeout(700); shot(g, 'a1-wall'); eq(g.evaluate("[document.querySelectorAll('.brick').length,getComputedStyle(document.querySelector('#wall')).opacity]"), [len(apps), '1'], 'wall of apps'); calls(g)
    keys(g, 'up'); shot(g, 'a2-inside'); eq((g.evaluate('mode'), T(g, '#now b'), T(g, '#now p')), ('apps', 'YouTube', 'Hold OK to take it off the bar'), 'into the wall'); keys(g, 'down', 'right', 'hold'); eq(T(g, '#now p').endswith('is on the bar.'), True, 'added'); shot(g, 'a3-added'); keys(g, *['down'] * 3); g.wait_for_timeout(300); shot(g, 'a4-end')
    q = g.evaluate("(()=>{const r=document.querySelector('#ring').getBoundingClientRect(),l=document.querySelector('#low').getBoundingClientRect();return r.bottom<l.top})()"); eq(q, True, 'the last row clears the bar'); keys(g, 'down', 'down'); eq((g.evaluate('mode'), g.evaluate('barApps()[at]')), ('bar', 'all'), 'down leaves'); calls(g); keys(g, 'ok', 'right', 'ok'); eq(calls(g), ['open com.nuvio.app'], 'opens an app'); keys(g, 'left'); keys(g, 'up'); eq(g.evaluate('mode') in ('list', 'apps'), True, 'up')
    g = page(False, now={}, shows=[], apps=[]); shot(g, '13-empty')
    for big, w in (('art2', 'art2'), ('gone', 'small')):
        g = page(False, now={}, shows=[dict(p='com.nuvio.app', n='Small Picture', e='', s='1', x='2', pos=0, dur=0, art='small', big=big, u='i:9')]); eq(g.evaluate("document.querySelector('.art.on').src") == 'https://launcher.invalid/full?id=' + w, True, 'sharp art ' + big)
    import random; random.seed(7)
    for ov in (True, False):
        g = page(ov)
        for i in range(1500): g.evaluate("k=>{k==='warn'?warn():k==='cards'?cards([{p:'com.nuvio.app'},{p:'x.1'}]):k==='wake'?wake({p:'com.nuvio.app',n:'A',dur:9e5,pos:1e5}):k==='learn'?learned(297,'KEYCODE_FEATURED_APP_1'):k==='size'?(st.size=st.size==='small'?'full':'small',draw()):key(k); if(mode==='off')show(JSON.parse(N.state()))}", random.choice(['left', 'right', 'up', 'down', 'ok', 'back', 'home', 'hold'] * 5 + ['warn', 'cards', 'wake', 'learn', 'size']))
        g.evaluate("leave();mode==='off'&&show(JSON.parse(N.state()));st.size='full';key('home');key('home');show(JSON.parse(N.state()))"); g.wait_for_timeout(900); eq(g.evaluate("Math.round(document.querySelector('#low').getBoundingClientRect().top)"), 429, 'random presses')
    b.close()
print('\n'.join(bad) or 'page ok')
