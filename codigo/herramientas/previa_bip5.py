import json, sys, math, os
from PIL import Image, ImageDraw, ImageFont
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'reloj-bip5'); S = 3; F = json.load(open(sys.argv[1], encoding="utf8"))
rgb = lambda c: ((c >> 16) & 255, (c >> 8) & 255, c & 255)
def cara(L):
    im = Image.new('RGB', (320*S, 380*S)); d = ImageDraw.Draw(im)
    for w in L:
        t, x, y, a, h = w['t'], w['x'], w['y'], w['w'], w['h']
        if t in ('FILL_RECT', 'BUTTON'):
            c = rgb(w.get('color') if t == 'FILL_RECT' else w['normal_color']); g = math.radians(w.get('angle') or 0); r = w.get('radius') or 0
            if t == 'FILL_RECT' and r >= h//2:                       # capsula girada sobre su centro
                cx, cy, k = x+a/2, y+h/2, a/2-h/2; p = [((cx+e*k*math.cos(g))*S, (cy+e*k*math.sin(g))*S) for e in (-1, 1)]
                d.line(p, fill=c, width=h*S); [d.ellipse((u-h*S/2, v-h*S/2, u+h*S/2, v+h*S/2), fill=c) for u, v in p]
            else: d.rounded_rectangle((x*S, y*S, (x+a)*S-1, (y+h)*S-1), r*S, fill=c)
        elif t == 'GRADKIENT_POLYLINE':
            for q in w['l']: d.line([((x+p['x'])*S, (y+p['y'])*S) for p in q], fill=rgb(w['line_color']), width=w['line_width']*S)
        elif t == 'IMG': 
            i = Image.open(f"{R}/assets/bip5/{w['src']}").convert('RGBA'); o = Image.new('RGBA', (a, h)); o.paste(i, (w.get('pos_x') or 0, w.get('pos_y') or 0))
            o = o.resize((a*S, h*S), Image.LANCZOS).rotate(-(w.get('angle') or 0), Image.BICUBIC, center=((w.get('center_x') or 0)*S, (w.get('center_y') or 0)*S)); im.paste(o, (x*S, y*S), o)
        while t == 'TEXT' and w.get('text_style') == 'ELLIPSIS' and d.textlength(w['text'], font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf', w['text_size']*S)) > a*S: w['text'] = w['text'].rstrip('…')[:-1] + '…'
        if t == 'TEXT' and w.get('text_style') == 'WRAP' and w['text']:
            f = ImageFont.truetype('C:/Windows/Fonts/arial.ttf', w['text_size']*S); l = ['']
            for q in w['text'].split():
                if d.textlength(l[-1]+' '+q, font=f) > a*S: l.append(q)
                else: l[-1] = (l[-1]+' '+q).strip()
            for j, q in enumerate(l): d.text((x*S, (y+j*w['text_size']*1.25)*S), q, font=f, fill=rgb(w['color']))
        elif t in ('TEXT', 'BUTTON') and w['text']:
            f = ImageFont.truetype('C:/Windows/Fonts/arial.ttf', w['text_size']*S); iz = w.get('align_h') == 'LEFT'; d.text(((x if iz else x+a/2)*S, (y+h/2)*S), w['text'], font=f, fill=rgb(w['color']), anchor='lm' if iz else 'mm')
            if d.textlength(w['text'], font=f) > a*S: print('texto ancho:', w['text'])
    m = Image.new('L', im.size); ImageDraw.Draw(m).rounded_rectangle((0, 0, 320*S-1, 380*S-1), 69*S, fill=255)
    o = Image.new('RGB', im.size, (70, 70, 70)); o.paste(im, (0, 0), m); return o.resize((320, 380), Image.LANCZOS)
K = ['espera', 'viaje'] + [k for k in F if k[0] == 'm'][:4] + ['pregunta', 'sin_senal', 'llego', 'reabierta'] + [k for k in ('vice', 'vice2', 'vice_pregunta', 'vice_llego', 'musica', 'musica2') if k in F]
h = Image.new('RGB', (5*340+20, -(-len(K)//5)*400+20), (70, 70, 70))
for k, n in enumerate(K): h.paste(cara(F[n]), (20+k % 5*340, 20+k//5*400))
h.save(sys.argv[2])
