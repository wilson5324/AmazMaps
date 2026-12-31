"""Imagenes de la app del Bip 5: achica las del Active Max y crea las piezas de calle que el reloj gira."""
import os
from PIL import Image, ImageDraw
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'); A, B = R + '/reloj/assets/default.r/', R + '/reloj-bip5/assets/bip5/'
TAM = dict(cruces=64, moto=44, icon=124, terminar=52, telefono_si=28, telefono_no=28)
for f in os.listdir(A):
    n = f[:-4]; t = TAM.get(n, 48); im = Image.open(A + f).convert('RGBA').resize((t, t), Image.LANCZOS)
    if n == 'terminar': o = Image.new('RGBA', (112, 68)); o.paste(im, (30, 12)); im = o   # borde transparente: zona de toque para usarla con guantes
    im.save(B + f)
for f in os.listdir(B + 'c'): os.remove(B + 'c/' + f)
# calle, via, via grande, tu ruta y borde negro de los puentes. Mismas medidas que ANCHO y ALTO en page/index.js
for tipo, (w, h, c) in enumerate(((5, 8, (60, 64, 74)), (8, 12, (120, 126, 138)), (11, 14, (120, 126, 138)), (10, 14, (0, 230, 118)), (15, 18, (0, 0, 0)))):
    for L in list(range(16, 121, 4)) + list(range(128, 441, 8)):
        W = (L + 15)//16*16; im = Image.new('RGBA', (W*4, h*4), c + (0,)); d = ImageDraw.Draw(im)
        d.rounded_rectangle((W*2 - L*2, h*2 - w*2, W*2 + L*2 - 1, h*2 + w*2 - 1), w*2, fill=c + (255,)); im.resize((W, h), Image.LANCZOS).save(f'{B}c/{tipo}_{L}.png')
print(len(os.listdir(B + 'c')), 'piezas')
