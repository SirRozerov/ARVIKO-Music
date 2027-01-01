#!/usr/bin/env python3
"""Convierte las capturas de CapturasTest (app/build/capturas) en las imágenes del README (docs/img)."""
import glob, os, re, sys
from PIL import Image, ImageDraw

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DE, A = os.path.join(RAIZ, "app/build/capturas"), os.path.join(RAIZ, "docs/img")
# Antes hay que sacar las capturas de colores: FONDO=Oscuro con COLOR=Azul, COLOR=Verde y COLOR=Morado, TIENDA=1 con FONDO=Oscuro y COLOR=Azul, y ASPECTOS=1.
PANTALLAS = {
    "app-Oscuro-Azul-Inicio": "inicio",
    "app-Oscuro-Azul-resumen": "resumen",
    "app-aspecto-null-reproductor": "reproductor",
    "app-letra": "letra",
    "app-Oscuro-Verde-Pistas": "pistas",
    "app-Oscuro-Verde-apariencia": "colores",
    "app-Oscuro-Morado-Listas": "listas",
    "app-cola": "cola",
    "app-carro": "carro",
    "app-Oscuro-Morado-numeros": "numeros",
    "app-Oscuro-Azul-descargas-llena": "descargas",
    "app-compartir": "compartir",
    "app-ajustar": "ajustar",
    "app-Oscuro-Azul-tienda-iconos": "tienda",
    "app-aspecto-Neon-reproductor": "aspecto",
}
# Estas salen de Waydroid (docs/capturas-videos): Robolectric no puede enseñar un video.
VIDEOS = {"videos-lista": "videos", "reproductor": "video", "reels": "reels", "compartir-video": "compartir-video"}
MASCOTA = {"Dancing": "baila", "Loading": "disco", "Searching": "busca", "Sleeping": "duerme", "Celebrate": "celebra"}


def redondear(im, radio):
    grande = Image.new("L", (im.width * 4, im.height * 4), 0)
    ImageDraw.Draw(grande).rounded_rectangle((0, 0, grande.width - 1, grande.height - 1), radio * 4, fill=255)
    im = im.convert("RGBA"); im.putalpha(grande.resize(im.size, Image.LANCZOS))
    return im


os.makedirs(A, exist_ok=True)
for de, a in PANTALLAS.items():
    im = Image.open(f"{DE}/{de}.png").convert("RGB")
    redondear(im.resize((600, round(im.height * 600 / im.width)), Image.LANCZOS), 44).save(f"{A}/{a}.png", optimize=True)

for de, a in VIDEOS.items():
    im = Image.open(f"{RAIZ}/docs/capturas-videos/{de}.png").convert("RGB")
    redondear(im.resize((600, round(im.height * 600 / im.width)), Image.LANCZOS), 44).save(f"{A}/{a}.png", optimize=True)

w = Image.open(f"{DE}/widget.png").convert("RGB")
redondear(w.crop((0, 0, w.width, w.height // 4)), 28).save(f"{A}/widget.png", optimize=True)

for modo, a in MASCOTA.items():
    rutas = sorted(glob.glob(f"{DE}/mascota/{modo}-*.png"), key=lambda r: int(re.search(r"-(\d+)-", r)[1]))
    if not rutas:
        sys.exit(f"Faltan los fotogramas de {modo}")
    cuadros = []
    for r in rutas:
        im = Image.open(r).convert("RGBA").resize((256, 256), Image.LANCZOS)
        p = im.convert("RGB").quantize(255, dither=Image.Dither.NONE)
        p.paste(255, im.getchannel("A").point(lambda v: 255 if v < 128 else 0))
        cuadros.append(p)
    cuadros[0].save(f"{A}/mascota-{a}.gif", save_all=True, append_images=cuadros[1:], loop=0, transparency=255, disposal=2,
                    duration=int(rutas[0].rsplit("-", 1)[1][:-4]))
