"""Convierte en imagen lo que guardo probar_reloj.mjs. Uso: previa_reloj.py salida.json previa.png"""
import json, os, sys
from PIL import Image, ImageDraw, ImageFont
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'reloj', 'assets', 'default.r'); S = 2; F = json.load(open(sys.argv[1], encoding='utf8'))
rgb = lambda c: ((c >> 16) & 255, (c >> 8) & 255, c & 255)
def cara(f):
    im = Image.new('RGB', (480*S, 480*S)); d = ImageDraw.Draw(im)
    for t in f['trazos']:
        c = rgb(t['color'])
        if t['q'] == 'rect': d.rectangle((t['x1']*S, t['y1']*S, t['x2']*S, t['y2']*S), fill=c)
        elif t['q'] == 'linea': d.line((t['x1']*S, t['y1']*S, t['x2']*S, t['y2']*S), fill=c, width=t['w']*S)
        elif t['q'] == 'circulo': x, y, r = t['center_x']*S, t['center_y']*S, t['radius']*S; d.ellipse((x-r, y-r, x+r, y+r), fill=c)
        else: d.polygon([(p['x']*S, p['y']*S) for p in t['data_array']], fill=c)
    for w in f['vivos']:
        x, y, a, h = w['x'], w['y'], w['w'], w['h']
        if w['t'] in ('FILL_RECT', 'BUTTON') and w.get('alpha') != 0: d.rounded_rectangle((x*S, y*S, (x+a)*S-1, (y+h)*S-1), w.get('radius', 0)*S, fill=rgb(w['color'] if w['t'] == 'FILL_RECT' else w['normal_color']))
        elif w['t'] == 'IMG': i = Image.open(os.path.join(A, w['src'])).convert('RGBA'); i = i.resize((i.width*S, i.height*S), Image.LANCZOS); im.paste(i, (round(x*S), round(y*S)), i)
        if w['t'] not in ('TEXT', 'BUTTON') or not w['text']: continue
        t = ImageFont.truetype('C:/Windows/Fonts/arial.ttf', w['text_size']*S); iz = w.get('align_h') == 'LEFT'; c = rgb(w['color'])
        while w.get('text_style') == 'ELLIPSIS' and d.textlength(w['text'], font=t) > a*S: w['text'] = w['text'].rstrip('…')[:-1] + '…'
        if w.get('text_style') == 'WRAP':
            l = ['']
            for q in w['text'].split():
                if d.textlength(l[-1] + ' ' + q, font=t) > a*S: l.append(q)
                else: l[-1] = (l[-1] + ' ' + q).strip()
            for j, q in enumerate(l): d.text((x*S, (y + j*w['text_size']*1.25)*S), q, font=t, fill=c)
        else:
            d.text(((x if iz else x + a/2)*S, (y + h/2)*S), w['text'], font=t, fill=c, anchor='lm' if iz else 'mm')
            if d.textlength(w['text'], font=t) > a*S: print('texto ancho:', w['text'])
    m = Image.new('L', im.size); ImageDraw.Draw(m).ellipse((0, 0, 480*S-1, 480*S-1), fill=255)
    o = Image.new('RGB', im.size, (70, 70, 70)); o.paste(im, (0, 0), m); return o.resize((480, 480), Image.LANCZOS)
K = ['viaje', 'vice', 'vice2', 'vice_pregunta', 'vice_llego', 'sin_senal', 'musica', 'musica2']
o = Image.new('RGB', (1500, 1500), (70, 70, 70))
for k, n in enumerate(K): o.paste(cara(F[n]), (10 + k % 3*500, 10 + k//3*500))
o.save(sys.argv[2])
