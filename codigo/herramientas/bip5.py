"""Imagenes de la app del Bip 5: achica las del Active Max y crea las piezas de calle que el reloj gira."""
import os
from PIL import Image, ImageDraw
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'); A, B = R + '/reloj/assets/default.r/', R + '/reloj-bip5/assets/bip5/'
TAM = dict(cruces=64, moto=44, icon=124, terminar=52, telefono_si=28, telefono_no=28, m_play=84, m_pausa=84, m_sig=84, m_ant=84, m_mas=84, m_menos=84)
os.makedirs(B + 'vice/c', exist_ok=True)
for f in [f for f in os.listdir(A) if f.endswith('.png')] + ['vice/' + f for f in os.listdir(A + 'vice')]:
    n = os.path.basename(f)[:-4]; t = TAM.get(n, 48); im = Image.open(A + f).convert('RGBA').resize((t, t), Image.LANCZOS)
    if n == 'terminar': o = Image.new('RGBA', (112, 68)); o.paste(im, (30, 12)); im = o   # borde transparente: zona de toque para usarla con guantes
    im.save(B + f)
# calle, via, via grande, tu ruta y borde oscuro de los puentes. Mismas medidas que ANCHO y ALTO, y mismos colores que TEMAS, en page/index.js
def piezas(carpeta, calle, via, ruta, borde):
    for f in os.listdir(carpeta): os.remove(carpeta + f)
    for tipo, (w, h, c) in enumerate(((5, 8, calle), (8, 12, via), (11, 14, via), (10, 14, ruta), (15, 18, borde))):
      for L in list(range(16, 121, 4)) + list(range(128, 441, 8)):
          W = (L + 15)//16*16; im = Image.new('RGBA', (W*4, h*4), c + (0,)); d = ImageDraw.Draw(im)
          d.rounded_rectangle((W*2 - L*2, h*2 - w*2, W*2 + L*2 - 1, h*2 + w*2 - 1), w*2, fill=c + (255,)); im.resize((W, h), Image.LANCZOS).save(f'{carpeta}{tipo}_{L}.png')
    print(len(os.listdir(carpeta)), 'piezas')
piezas(B + 'c/', (60, 64, 74), (120, 126, 138), (0, 230, 118), (0, 0, 0))
piezas(B + 'vice/c/', (74, 63, 114), (166, 152, 214), (255, 79, 163), (11, 8, 22))
