#!/usr/bin/env python3
"""Genera los PNG/ICO de Piloto-PC desde la geometría de logo.svg (timón + cursor)."""
from PIL import Image, ImageDraw, ImageFont
import os
AQUI=os.path.dirname(os.path.abspath(__file__))
ABISMO=(11,13,16,255); AMBAR=(255,178,36,255); HUESO=(236,233,226,255); CLARO=(247,244,238,255)
def icono(lado, fondo=ABISMO, redondeado=True):
    S=4; n=lado*S; im=Image.new('RGBA',(n,n),(0,0,0,0)); d=ImageDraw.Draw(im)
    if fondo:
        if redondeado: d.rounded_rectangle([0,0,n-1,n-1],radius=int(n*0.22),fill=fondo)
        else: d.rectangle([0,0,n,n],fill=fondo)
    c=n/2; r=n*0.30; w=int(n*0.065)
    # radios del timón: izquierda, derecha y abajo (centrados por construcción)
    for (x,y) in [(c-r,c),(c+r,c),(c,c+r)]:
        d.line([c,c,x,y],fill=AMBAR,width=w)
    d.ellipse([c-r,c-r,c+r,c+r],outline=AMBAR,width=w)
    hr=n*0.085; d.ellipse([c-hr,c-hr,c+hr,c+hr],fill=AMBAR)
    # cursor hueso con borde abismo, punta al centro del timón
    pts=[(0.60,0.585),(0.80,0.76),(0.715,0.765),(0.745,0.855),(0.685,0.88),(0.655,0.795),(0.585,0.845)]
    P=[(x*n,y*n) for x,y in pts]
    d.polygon(P,fill=HUESO,outline=ABISMO,width=max(2,int(n*0.018)))
    return im.resize((lado,lado),Image.LANCZOS)
def fuente(tam,bold=True):
    p='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf' if bold else '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
    return ImageFont.truetype(p,tam)
def banner(claro=False):
    W,H=1280,640; bg=CLARO if claro else ABISMO; tx=(20,22,26,255) if claro else HUESO
    im=Image.new('RGBA',(W,H),bg); d=ImageDraw.Draw(im)
    # halo ámbar sutil tras el icono
    for i in range(60,0,-4):
        a=int(26*(1-i/60)); d.ellipse([150-i,140-i,510+i,500+i],fill=(255,178,36,a))
    im.alpha_composite(icono(360), (150,140))
    d.text((570,205),'Piloto-PC',font=fuente(104),fill=tx)
    d.rectangle([574,338,694,348],fill=AMBAR)
    d.text((572,372),'Tu PC en tu mano',font=fuente(46,False),fill=tx)
    d.text((572,442),'Ratón · teclado · pantalla · mandos',font=fuente(30,False),fill=(120,126,134,255) if claro else (154,163,173,255))
    return im
if __name__=='__main__':
    icono(1024).save(f'{AQUI}/logo.png')
    icono(512,fondo=None).save(f'{AQUI}/logo-transparente.png')
    for s in (16,32,48,64,128,256,512): icono(s).save(f'{AQUI}/icono-{s}.png')
    icono(256).save(f'{AQUI}/piloto-pc.ico',sizes=[(16,16),(32,32),(48,48),(64,64),(128,128),(256,256)])
    icono(64).save(f'{AQUI}/favicon.png')
    banner().save(f'{AQUI}/banner.png'); banner(True).save(f'{AQUI}/banner-claro.png')
    banner().save(f'{AQUI}/social-1280x640.png')
    print('marca OK')
