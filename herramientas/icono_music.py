#!/usr/bin/env python3
"""
Genera el icono de ARVIKO Music (adaptable, vectorial), el vector de arranque y una vista previa PNG.

Misma familia que Shop y Connect: fondo casi negro, círculo azul→cian con dos cortes, órbita que pasa
por delante y por detrás de ARVIKO pixel-art y estrella de cuatro puntas. Sello de Music: ARVIKO con
auriculares, sin antena, y dos notas musicales. Todo en azul y cian; nunca morado.
Los píxeles del cuerpo vienen de ARVIKO Connect (mascota-base.txt, mismo cuerpo que Shop).
"""
import math, os, subprocess
from collections import defaultdict

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(RAIZ, "app/src/main/res")
AQUI = os.path.dirname(os.path.abspath(__file__))
FONDO = "#01020B"; AZUL = "#1050FF"; CIAN = "#1BFBFD"; CLARO = "#3D8BFF"
OJO = "#01020B"; MEJILLA = "#FF8CAA"

pix = {}
for l in open(os.path.join(AQUI, "mascota-base.txt")):
    x, y, c = l.split(); pix[(int(x), int(y))] = c.upper()
# Sin antena: fuera la bolita y su tallo.
for k, c in list(pix.items()):
    x, y = k
    if y <= 5 and x >= 17: del pix[k]
    elif x == 18 and 6 <= y <= 8: del pix[k]

# La mano derecha asoma por debajo de la almohadilla, sin tocarla.
for (x, y) in [(20, 16), (21, 16), (20, 17), (21, 17), (20, 18), (21, 18)]:
    pix[(x - 1, y + 5)] = pix.pop((x, y))

# Auriculares: diadema que abraza la cabeza y dos almohadillas.
BAND = "#EBF0FF"; BAND_SOMBRA = "#78C8FF"; CUP = "#0A3FB0"; CUP_LUZ = CIAN
cx_, cy_ = 11.0, 15.0
for k in range(0, 181):
    a = math.radians(180 + k)
    x = round(cx_ + 10.0 * math.cos(a)); y = round(cy_ + 10.2 * math.sin(a))
    pix[(x, y)] = BAND
    pix.setdefault((x, y + 1), BAND_SOMBRA) if (x, y + 1) not in pix else None
for x0 in (0, 20):
    for dx in range(3):
        for y in range(12, 20):
            pix[(x0 + dx, y)] = "#1050FF"
    for y in (14, 15, 16, 17):
        pix[(x0 + 1, y)] = CUP_LUZ
    for dx in range(3): pix[(x0 + dx, 11)] = BAND

xs = [p[0] for p in pix]; ys = [p[1] for p in pix]
ESC = 1.85
cx = (min(xs) + max(xs) + 1) / 2; cy = (min(ys) + max(ys) + 1) / 2
TX = 54 - cx * ESC; TY = 55 - cy * ESC

def cuadros(lista): return "".join(f"M{x},{y}h1v1h-1z" for x, y in lista)

def mascota(mono=False):
    por = defaultdict(list)
    for (x, y), c in pix.items():
        if mono:
            if c in (OJO, MEJILLA): continue
            # En un solo color la almohadilla pegada se fundiría con la cara.
            if x == 19 and 11 <= y <= 20: continue
            c = "#FFFFFF"
        por[c].append((x, y))
    paths = "\n".join(f'            <path android:fillColor="{c}" android:pathData="{cuadros(l)}" />' for c, l in por.items())
    return (f'        <group android:name="arviko" android:translateX="{TX:.2f}" android:translateY="{TY:.2f}"\n'
            f'            android:scaleX="{ESC}" android:scaleY="{ESC}">\n{paths}\n        </group>')

def polilinea(p): return "M" + "L".join(f"{x:.2f},{y:.2f}" for x, y in p)

def arco(cx, cy, rx, ry, giro, desde, hasta, pasos=48):
    g = math.radians(giro); out = []
    for k in range(pasos + 1):
        t = desde + (hasta - desde) * k / pasos
        x = rx * math.cos(t); y = ry * math.sin(t)
        out.append((cx + x * math.cos(g) - y * math.sin(g), cy + x * math.sin(g) + y * math.cos(g)))
    return polilinea(out)

def grad(a, b, x0=22, y0=22, x1=86, y1=86):
    return (f'<aapt:attr name="android:strokeColor"><gradient android:type="linear" android:startX="{x0}" '
            f'android:startY="{y0}" android:endX="{x1}" android:endY="{y1}" android:startColor="{a}" android:endColor="{b}" /></aapt:attr>')

def trazo(d, ancho, color, mono, nombre=None, alfa=None):
    n = f' android:name="{nombre}"' if nombre else ""
    al = f' android:strokeAlpha="{alfa}"' if alfa is not None else ""
    if mono or not color.startswith("<"):
        c = "#FFFFFF" if mono else color
        return f'        <path{n} android:pathData="{d}" android:strokeColor="{c}" android:strokeWidth="{ancho}" android:strokeLineCap="round"{al} />'
    return f'        <path{n} android:pathData="{d}" android:strokeWidth="{ancho}" android:strokeLineCap="round"{al}>\n            {color}\n        </path>'

def estrella(x, y, r):
    pts = []
    for k in range(4):
        a0 = k * math.pi / 2 - math.pi / 2; pts.append((x + r * math.cos(a0), y + r * math.sin(a0)))
        a1 = a0 + math.pi / 4; pts.append((x + r * 0.24 * math.cos(a1), y + r * 0.24 * math.sin(a1)))
    return polilinea(pts) + "Z"

def nota(x, y, s):
    # Corchea: cabeza redonda, plica y bandera.
    cabeza = f"M{x:.2f},{y:.2f}m-{2.1*s:.2f},0a{2.1*s:.2f},{1.6*s:.2f} -20 1,0 {4.2*s:.2f},0a{2.1*s:.2f},{1.6*s:.2f} -20 1,0 -{4.2*s:.2f},0z"
    plica = f"M{x+1.9*s:.2f},{y-0.3*s:.2f}L{x+1.9*s:.2f},{y-9*s:.2f}Q{x+4.5*s:.2f},{y-8*s:.2f} {x+4.6*s:.2f},{y-5*s:.2f}"
    return cabeza, plica

def primer_plano(mono=False, notas_alfa=1):
    circ = grad(AZUL, CIAN); orb = grad(CLARO, CIAN, 22, 60, 86, 48)
    C = (54, 54)
    partes = [
        trazo(arco(*C, 33, 33, 0, math.radians(-60), math.radians(150)), 1.6, circ, mono),
        trazo(arco(*C, 33, 33, 0, math.radians(165), math.radians(285)), 1.6, circ, mono),
        trazo(arco(54, 66, 33, 10, -18, math.pi * 1.06, math.pi * 1.94), 2.4, orb, mono),
        mascota(mono),
        trazo(arco(54, 66, 33, 10, -18, math.pi * 0.06, math.pi * 0.94), 2.4, orb, mono),
    ]
    for nombre, (x, y, s) in (("nota1", (25, 36, 1.0)), ("nota2", (80, 31, 0.85))):
        cab, pli = nota(x, y, s)
        col = "#FFFFFF" if mono else (CIAN if nombre == "nota1" else CLARO)
        partes.append(f'        <path android:name="{nombre}" android:pathData="{cab}" android:fillColor="{col}" android:fillAlpha="{notas_alfa}" />')
        partes.append(f'        <path android:name="{nombre}_plica" android:pathData="{pli}" android:strokeColor="{col}" android:strokeWidth="1.3" android:strokeLineCap="round" android:strokeAlpha="{notas_alfa}" />')
    partes.append(f'        <path android:name="estrella" android:fillColor="{"#FFFFFF" if mono else CIAN}" android:pathData="{estrella(72, 20, 4.4)}" />')
    if mono:
        partes = [p for k, p in enumerate(partes) if k not in (2, 4)]
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Generado por herramientas/icono_music.py: no editar a mano. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
{chr(10).join(partes)}
</vector>
'''

FONDO_XML = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Generado por herramientas/icono_music.py: fondo casi negro de la familia con un halo azul suave. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z" android:fillColor="{FONDO}" />
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="radial" android:centerX="54" android:centerY="54" android:gradientRadius="46"
                android:startColor="#400A6CFF" android:endColor="#000A6CFF" />
        </aapt:attr>
    </path>
</vector>
'''

ADAPTABLE = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
'''

SPLASH = '''<?xml version="1.0" encoding="utf-8"?>
<!-- Generado por herramientas/icono_music.py. Android quita la animación si el sistema tiene las animaciones quitadas. -->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"
    android:drawable="@drawable/ic_splash_vector">
    <target android:name="arviko">
        <aapt:attr name="android:animation">
            <set>
                <objectAnimator android:propertyName="translateY" android:duration="200" android:startOffset="60"
                    android:valueFrom="{ty}" android:valueTo="{arriba}" android:interpolator="@android:interpolator/decelerate_quad" />
                <objectAnimator android:propertyName="translateY" android:duration="200" android:startOffset="260"
                    android:valueFrom="{arriba}" android:valueTo="{ty}" android:interpolator="@android:interpolator/accelerate_quad" />
                <objectAnimator android:propertyName="translateY" android:duration="180" android:startOffset="480"
                    android:valueFrom="{ty}" android:valueTo="{medio}" android:interpolator="@android:interpolator/decelerate_quad" />
                <objectAnimator android:propertyName="translateY" android:duration="180" android:startOffset="660"
                    android:valueFrom="{medio}" android:valueTo="{ty}" android:interpolator="@android:interpolator/accelerate_quad" />
            </set>
        </aapt:attr>
    </target>
    <target android:name="nota1">
        <aapt:attr name="android:animation">
            <objectAnimator android:propertyName="fillAlpha" android:duration="220" android:startOffset="300" android:valueFrom="0" android:valueTo="1" />
        </aapt:attr>
    </target>
    <target android:name="nota1_plica">
        <aapt:attr name="android:animation">
            <objectAnimator android:propertyName="strokeAlpha" android:duration="220" android:startOffset="300" android:valueFrom="0" android:valueTo="1" />
        </aapt:attr>
    </target>
    <target android:name="nota2">
        <aapt:attr name="android:animation">
            <objectAnimator android:propertyName="fillAlpha" android:duration="220" android:startOffset="520" android:valueFrom="0" android:valueTo="1" />
        </aapt:attr>
    </target>
    <target android:name="nota2_plica">
        <aapt:attr name="android:animation">
            <objectAnimator android:propertyName="strokeAlpha" android:duration="220" android:startOffset="520" android:valueFrom="0" android:valueTo="1" />
        </aapt:attr>
    </target>
</animated-vector>
'''

def escribir(ruta, texto):
    ruta = os.path.join(RES, ruta); os.makedirs(os.path.dirname(ruta), exist_ok=True)
    open(ruta, "w").write(texto); print("escrito", os.path.relpath(ruta, RAIZ))

def vista_previa():
    # Dibujo equivalente en PNG para ver el icono antes de dejarlo fijo.
    from PIL import Image, ImageDraw
    S = 24; N = 108 * S
    im = Image.new("RGB", (N, N), FONDO); d = ImageDraw.Draw(im, "RGBA")
    def hexa(c, a=255): return tuple(int(c[i:i+2], 16) for i in (1, 3, 5)) + (a,)
    for r in range(46 * S, 0, -S):
        d.ellipse((54*S - r, 54*S - r, 54*S + r, 54*S + r), fill=hexa("#0A6CFF", int(64 * (1 - r / (46 * S))**1.2)))
    def linea(pathd, ancho, col):
        pts = [tuple(float(v) * S for v in p.split(",")) for p in pathd[1:].split("L")]
        d.line(pts, fill=hexa(col), width=int(ancho * S), joint="curve")
        for p in (pts[0], pts[-1]): d.ellipse((p[0]-ancho*S/2, p[1]-ancho*S/2, p[0]+ancho*S/2, p[1]+ancho*S/2), fill=hexa(col))
    linea(arco(54, 54, 33, 33, 0, math.radians(-60), math.radians(150)), 1.6, "#2A8CFF")
    linea(arco(54, 54, 33, 33, 0, math.radians(165), math.radians(285)), 1.6, "#2A8CFF")
    linea(arco(54, 66, 33, 10, -18, math.pi * 1.06, math.pi * 1.94), 2.4, "#3D8BFF")
    for (x, y), c in pix.items():
        d.rectangle((TX*S + x*ESC*S, TY*S + y*ESC*S, TX*S + (x+1)*ESC*S - 1, TY*S + (y+1)*ESC*S - 1), fill=hexa(c))
    linea(arco(54, 66, 33, 10, -18, math.pi * 0.06, math.pi * 0.94), 2.4, "#1BFBFD")
    for (x, y, s), col in (((25, 36, 1.0), CIAN), ((80, 31, 0.85), CLARO)):
        d.ellipse((x*S - 2.1*s*S, y*S - 1.6*s*S, x*S + 2.1*s*S, y*S + 1.6*s*S), fill=hexa(col))
        linea(f"M{x+1.9*s:.2f},{y-0.3*s:.2f}L{x+1.9*s:.2f},{y-9*s:.2f}L{x+4.5*s:.2f},{y-6*s:.2f}", 1.3, col)
    r = 4.4; star = [(72 + r*math.cos(k*math.pi/4 - math.pi/2) * (1 if k % 2 == 0 else .24), 20 + r*math.sin(k*math.pi/4 - math.pi/2) * (1 if k % 2 == 0 else .24)) for k in range(8)]
    d.polygon([(a*S, b*S) for a, b in star], fill=hexa(CIAN))
    # El del README: el dibujo más de cerca, con esquinas redondas como los de Shop y Connect.
    cerca = im.crop((16*S, 14*S, 92*S, 90*S)).resize((520, 520), Image.LANCZOS)
    esquinas = Image.new("L", (2080, 2080), 0); ImageDraw.Draw(esquinas).rounded_rectangle((0, 0, 2079, 2079), 460, fill=255)
    cerca.putalpha(esquinas.resize((520, 520), Image.LANCZOS)); cerca.save(os.path.join(RAIZ, "docs/img/icono.png"), optimize=True)
    # Máscara redonda para ver cómo queda en el teléfono.
    im = im.resize((432, 432), Image.LANCZOS)
    m = Image.new("L", (432, 432), 0); ImageDraw.Draw(m).ellipse((0, 0, 431, 431), fill=255)
    out = Image.new("RGB", (900, 450), "#000000"); out.paste(im, (9, 9))
    redondo = Image.new("RGB", (432, 432), "#000000"); redondo.paste(im, (0, 0), m); out.paste(redondo, (459, 9))
    ruta = os.path.join(RAIZ, "entregas/icono-vista-previa.png"); os.makedirs(os.path.dirname(ruta), exist_ok=True); out.save(ruta); print("vista previa", ruta)

if __name__ == "__main__":
    import sys
    if "--preview" not in sys.argv:
        escribir("drawable/ic_launcher_foreground.xml", primer_plano())
        escribir("drawable/ic_launcher_monochrome.xml", primer_plano(mono=True))
        escribir("drawable/ic_launcher_background.xml", FONDO_XML)
        escribir("drawable/ic_splash_vector.xml", primer_plano(notas_alfa=0))
        escribir("drawable/splash_animado.xml", SPLASH.format(ty=f"{TY:.2f}", arriba=f"{TY - 5:.2f}", medio=f"{TY - 2.5:.2f}"))
        escribir("mipmap-anydpi-v26/ic_launcher.xml", ADAPTABLE)
        escribir("mipmap-anydpi-v26/ic_launcher_round.xml", ADAPTABLE)
    vista_previa()
