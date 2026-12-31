"""Dibuja como en el reloj los mapas guardados por RecorridoTest. Uso: dibujar.py carpeta ruta salida.png s1 s2..."""
import json, sys
from PIL import Image, ImageDraw, ImageFont
F = lambda n: ImageFont.truetype('C:/Windows/Fonts/arialbd.ttf', n)
def dibujar(m, p):
    K = 2; im = Image.new('RGB', (480*K, 480*K)); d = ImageDraw.Draw(im)
    def linea(v, w, c):
        q = [(v[i]*K, v[i+1]*K) for i in range(0, len(v), 2)]
        for a, b in zip(q, q[1:]): d.line((a, b), fill=c, width=w*K)
        if w > 8:
            r = w//2*K
            for x, y in q: d.ellipse((x-r, y-r, x+r, y+r), fill=c)
    for v in m['vias']:
        if v[1] & 2: linea(v[2:], v[0]+6, (0, 0, 0))
        linea(v[2:], v[0], (120, 126, 138) if v[1] & 1 else (60, 64, 74))
    linea(m['ruta'], 19, (0, 0, 0)); linea(m['ruta'], 13, (0, 230, 118))
    t = m['punta']
    if t: d.polygon([(t[i]*K, t[i+1]*K) for i in (0, 2, 4)], fill=(0, 230, 118))
    x, y = p['x']*K, p['y']*K; d.ellipse((x-38, y-38, x+38, y+38), fill=(0, 0, 0)); d.ellipse((x-30, y-30, x+30, y+30), fill=(255, 255, 255))
    d.rectangle((0, 0, 960, 188), fill=0); d.rectangle((0, 840, 960, 960), fill=0)
    D = f"{p['d']} m" if p['d'] < 1000 else f"{p['d']/1000:.1f} km"
    d.text((480, 66), p['t'], font=F(54), fill=(0, 230, 118), anchor='mm'); d.text((480, 136), D, font=F(72), fill='white', anchor='mm')
    d.text((480, 878), p['pie'], font=F(44), fill='white', anchor='mm')
    im = im.resize((480, 480), Image.LANCZOS); mk = Image.new('L', (480, 480)); ImageDraw.Draw(mk).ellipse((0, 0, 479, 479), fill=255)
    s = Image.new('RGB', (480, 480), (70, 70, 70)); s.paste(im, (0, 0), mk); return s
if __name__ == '__main__':
    L = [json.loads(l) for l in open(f'{sys.argv[1]}/r{sys.argv[2]}.jsonl', encoding='utf8')]
    pedidos = [int(a) for a in sys.argv[4:]]; fotos = []; m = None
    for l in L:
        m = l.get('mapa', m)
        if l['s'] in pedidos: fotos.append(dibujar(m, l['pos']))
    c = min(4, len(fotos)); h = Image.new('RGB', (500*c, 500*((len(fotos)+c-1)//c)), (70, 70, 70))
    for i, f in enumerate(fotos): h.paste(f, (500*(i % c)+10, 500*(i//c)+10))
    h.save(sys.argv[3])
