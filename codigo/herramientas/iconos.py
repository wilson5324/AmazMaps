"""Crea las imagenes del reloj: flechas de giro, icono y boton de terminar."""
import math, os
from PIL import Image, ImageDraw
K = 8; VERDE = (0, 230, 118, 255); GRIS = (120, 126, 138, 255)
SAL = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'reloj', 'assets', 'default.r')

def lienzo(n): im = Image.new('RGBA', (n*K, n*K), (0, 0, 0, 0)); return im, ImageDraw.Draw(im)
TEMA = ''                                                 # carpeta del tema
def guardar(im, n, nombre): im.resize((n, n), Image.LANCZOS).save(os.path.join(SAL, TEMA, nombre + '.png'))
def trazo(d, p, w, c):
    p = [(x*K, y*K) for x, y in p]; r = w*K/2
    for a, b in zip(p, p[1:]): d.line((a, b), fill=c, width=int(w*K))
    for x, y in p: d.ellipse((x-r, y-r, x+r, y+r), fill=c)
def punta(d, x, y, ang, t=13, c=None):
    """ang en grados: 0 arriba, 90 derecha."""
    a = math.radians(ang); f = (math.sin(a), -math.cos(a)); l = (math.cos(a), math.sin(a))
    d.polygon([((x+f[0]*t)*K, (y+f[1]*t)*K), ((x+l[0]*t-f[0]*3)*K, (y+l[1]*t-f[1]*3)*K), ((x-l[0]*t-f[0]*3)*K, (y-l[1]*t-f[1]*3)*K)], fill=c or VERDE)
def arco(cx, cy, r, a, b):
    """Puntos de a hasta b grados (0 arriba, horario)."""
    n = 40; return [(cx + r*math.sin(math.radians(a+(b-a)*i/n)), cy - r*math.cos(math.radians(a+(b-a)*i/n))) for i in range(n+1)]

def flecha(nombre, puntos, fin, ang, espejo=True):
    im, d = lienzo(56); trazo(d, puntos, 8, VERDE); punta(d, *fin, ang); guardar(im, 56, 'f_' + nombre + ('_der' if espejo else ''))
    if espejo: guardar(im.transpose(Image.FLIP_LEFT_RIGHT), 56, 'f_' + nombre + '_izq')

def indicaciones():
    flecha('recto', [(28, 50), (28, 20)], (28, 18), 0, False)
    flecha('giro', [(14, 50), (14, 28)] + arco(22, 28, 8, -90, 0) + [(38, 20)], (39, 20), 90)
    flecha('suave', [(18, 50), (18, 34), (33, 19)], (34, 18), 45)
    flecha('cerrado', [(12, 50), (12, 10), (33, 31)], (34, 32), 135)
    flecha('retorno', [(42, 50), (42, 22)] + arco(29, 22, 13, 90, -90) + [(16, 34)], (16, 35), 180, False)

    # Rotonda: k*45 grados es el giro real entre la entrada y la salida (0 recto, 2 derecha, 4 retorno, 6 izquierda)
    for k in range(8):
        im, d = lienzo(56); c, r = 28, 9
        sal = 222 if k == 4 else k*45; ini = 180
        trazo(d, arco(c, c, r, 0, 360), 4, GRIS); trazo(d, [(c, 53), (c, c+r)], 5.5, VERDE)
        fin = sal if sal < ini else sal - 360
        trazo(d, arco(c, c, r, ini, fin), 5.5, VERDE)          # se rodea en sentido antihorario
        f = lambda q: (c + q*math.sin(math.radians(sal)), c - q*math.cos(math.radians(sal)))
        trazo(d, [f(r), f(18)], 5.5, VERDE); punta(d, *f(17), sal, 10); guardar(im, 56, f'f_rotonda{k}')

    im, d = lienzo(56)                                        # bandera de llegada
    trazo(d, [(16, 50), (16, 8)], 5, VERDE); d.polygon([(x*K, y*K) for x, y in ((16, 8), (46, 8), (38, 18), (46, 28), (16, 28))], fill=VERDE); guardar(im, 56, 'f_destino')

im, d = lienzo(64)                                        # terminar viaje
d.ellipse((2*K, 2*K, 62*K, 62*K), fill=(229, 57, 53, 255))
for a, b in (((22, 22), (42, 42)), ((42, 22), (22, 42))): trazo(d, [a, b], 6, (255, 255, 255, 255))
guardar(im, 64, 'terminar')

def telefono(nombre, c):                                  # conexion con el telefono
    im, d = lienzo(36)
    d.rounded_rectangle((9*K, 3*K, 27*K, 33*K), 4*K, fill=c); d.rectangle((12*K, 7*K, 24*K, 26*K), fill=(0, 0, 0, 255)); d.ellipse((16.5*K, 28*K, 19.5*K, 31*K), fill=(0, 0, 0, 255))
    if nombre == 'telefono_no': trazo(d, [(5, 5), (31, 31)], 7, (0, 0, 0, 255)); trazo(d, [(5, 5), (31, 31)], 3, c)
    guardar(im, 36, nombre)
telefono('telefono_no', (255, 82, 82, 255))

# Control de musica. Borde transparente: zona de toque para usarlo con guantes
BLANCO = (255, 255, 255, 255)
def forma(d, p, c): d.polygon([(x*K, y*K) for x, y in p], fill=c)
def reproducir():
    for nombre in ('m_play', 'm_pausa'):
        im, d = lienzo(112); d.ellipse((8*K, 8*K, 104*K, 104*K), fill=VERDE)
        if nombre == 'm_play': forma(d, ((44, 34), (44, 78), (80, 56)), (0, 0, 0, 255))
        else: [d.rounded_rectangle((x*K, 36*K, (x+12)*K, 76*K), 3*K, fill=(0, 0, 0, 255)) for x in (38, 62)]
        guardar(im, 112, nombre)
im, d = lienzo(112)
for x in (32, 54): forma(d, ((x, 36), (x, 76), (x+24, 56)), BLANCO)
d.rectangle((78*K, 36*K, 83*K, 76*K), fill=BLANCO); guardar(im, 112, 'm_sig'); guardar(im.transpose(Image.FLIP_LEFT_RIGHT), 112, 'm_ant')
for nombre in ('m_mas', 'm_menos'):
    im, d = lienzo(112); forma(d, ((26, 48), (36, 48), (50, 36), (50, 76), (36, 64), (26, 64)), BLANCO); trazo(d, [(64, 56), (86, 56)], 6, BLANCO)
    if nombre == 'm_mas': trazo(d, [(75, 45), (75, 67)], 6, BLANCO)
    guardar(im, 112, nombre)

def icono(n, nombre, fondo):                              # marcador con la glorieta, igual que en el telefono (100 x 100)
    W = 1000; im = Image.new('RGBA', (W, W)); d = ImageDraw.Draw(im); e = lambda p: [(x*10, y*10) for x, y in p]; NOCHE = (15, 20, 27, 255); BLANCO = (255, 255, 255, 255)
    for y in range(W): d.line((0, y, W, y), fill=tuple(round(a + (b-a)*y/W) for a, b in zip(*fondo)) + (255,))
    circulo = lambda x, y, r, c: d.ellipse(e(((x-r, y-r), (x+r, y+r))), fill=c)
    circulo(50, 42, 25, NOCHE); d.polygon(e(((30.19, 57.25), (69.81, 57.25), (50, 83))), fill=NOCHE)
    circulo(50, 42, 12.5, (120, 130, 143, 255)); circulo(50, 42, 7.5, NOCHE)
    d.arc((372, 292, 628, 548), 0, 90, fill=BLANCO, width=55); d.line(e(((50, 52), (50, 62))), fill=BLANCO, width=55); [circulo(x, y, 2.75, BLANCO) for x, y in ((50, 62), (50, 52), (60, 42))]
    d.polygon(e(((69.5, 42), (60.1, 35.8), (60.1, 48.2))), fill=BLANCO); d.line(e(((60, 42), (63, 42))), fill=BLANCO, width=55)
    m = Image.new('L', (W, W)); ImageDraw.Draw(m).ellipse((0, 0, W-1, W-1), fill=255); im.putalpha(m); im.resize((n, n), Image.LANCZOS).save(os.path.join(SAL, TEMA, nombre + '.png'))
FONDO = ((0, 240, 130), (0, 176, 112))
def del_tema(): indicaciones(); icono(88, 'cruces', FONDO); telefono('telefono_si', VERDE); reproducir()
del_tema()
icono(Image.open(os.path.join(SAL, 'icon.png')).size[0], 'icon', FONDO)

TEMA, VERDE, FONDO = 'vice', (255, 79, 163, 255), ((255, 110, 180), (200, 50, 140)); GRIS = (166, 152, 214, 255)   # tema Vice
os.makedirs(os.path.join(SAL, TEMA), exist_ok=True); del_tema()
