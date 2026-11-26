# Escalas tonales aproximando HCT con CIELCh (tono = L*): la crominancia se reduce hasta caber en sRGB.
import math
def lab_a_srgb(L,a,b):
    fy=(L+16)/116; fx=fy+a/500; fz=fy-b/200
    def f(t): return t**3 if t**3>0.008856 else (t-16/116)/7.787
    X,Y,Z=0.95047*f(fx),1.0*f(fy),1.08883*f(fz)
    r= 3.2404542*X-1.5371385*Y-0.4985314*Z
    g=-0.9692660*X+1.8760108*Y+0.0415560*Z
    bb=0.0556434*X-0.2040259*Y+1.0572252*Z
    def gam(c): return 12.92*c if c<=0.0031308 else 1.055*c**(1/2.4)-0.055
    return [gam(c) for c in (r,g,bb)]
def tono(h,c,L):
    if L>=85: c=min(c,22)
    if L>=95: c=min(c,10)
    if L>=100: return 'FFFFFF'
    if L<=0: return '000000'
    while True:
        a=c*math.cos(math.radians(h)); b=c*math.sin(math.radians(h))
        rgb=lab_a_srgb(L,a,b)
        if all(-1e-4<=x<=1+1e-4 for x in rgb) or c<=0.01: break
        c*=0.97
    return ''.join('%02X'%round(min(1,max(0,x))*255) for x in rgb)
def esquema(nombre,p,s,t,n,nv,e=(30,75),tp=40):
    P=lambda L:tono(*p,L); S=lambda L:tono(*s,L); T=lambda L:tono(*t,L); N=lambda L:tono(*n,L); V=lambda L:tono(*nv,L); E=lambda L:tono(*e,L)
    claro=dict(primary=P(tp),onPrimary=P(100),primaryContainer=P(90),onPrimaryContainer=P(10),inversePrimary=P(80),
      secondary=S(40),onSecondary=S(100),secondaryContainer=S(90),onSecondaryContainer=S(10),
      tertiary=T(40),onTertiary=T(100),tertiaryContainer=T(90),onTertiaryContainer=T(10),
      background=N(98),onBackground=N(10),surface=N(98),onSurface=N(10),surfaceVariant=V(90),onSurfaceVariant=V(30),
      surfaceTint=P(tp),inverseSurface=N(20),inverseOnSurface=N(95),error=E(40),onError=E(100),errorContainer=E(90),onErrorContainer=E(10),
      outline=V(50),outlineVariant=V(80),scrim=N(0),surfaceBright=N(98),surfaceDim=N(87),
      surfaceContainerLowest=N(100),surfaceContainerLow=N(96),surfaceContainer=N(94),surfaceContainerHigh=N(92),surfaceContainerHighest=N(90))
    oscuro=dict(primary=P(80),onPrimary=P(20),primaryContainer=P(30),onPrimaryContainer=P(90),inversePrimary=P(40),
      secondary=S(80),onSecondary=S(20),secondaryContainer=S(30),onSecondaryContainer=S(90),
      tertiary=T(80),onTertiary=T(20),tertiaryContainer=T(30),onTertiaryContainer=T(90),
      background=N(6),onBackground=N(90),surface=N(6),onSurface=N(90),surfaceVariant=V(30),onSurfaceVariant=V(80),
      surfaceTint=P(80),inverseSurface=N(90),inverseOnSurface=N(20),error=E(80),onError=E(20),errorContainer=E(30),onErrorContainer=E(90),
      outline=V(60),outlineVariant=V(30),scrim=N(0),surfaceBright=N(24),surfaceDim=N(6),
      surfaceContainerLowest=N(4),surfaceContainerLow=N(10),surfaceContainer=N(12),surfaceContainerHigh=N(17),surfaceContainerHighest=N(22))
    out=[]
    for modo,d,fun in (('Claro',claro,'lightColorScheme'),('Oscuro',oscuro,'darkColorScheme')):
        out.append(f'internal val {nombre}{modo} = {fun}(')
        for k,v in d.items(): out.append(f'    {k} = Color(0xFF{v}),')
        out.append(')\n')
    return '\n'.join(out)
# (tono de color h en grados LCh, crominancia)
print(esquema('AzulPizarra',(282,48),(270,14),(320,30),(270,4),(270,9),tp=35))
print(esquema('VerdePetroleo',(205,34),(205,12),(40,44),(200,4),(200,9)))
print(esquema('TintaAmbar',(275,30),(270,8),(80,62),(270,3),(270,7),tp=22))
# fase 29A, tras probar el piloto: tres más
print(esquema('Granate',(8,42),(10,12),(60,40),(10,4),(10,8),tp=30))
print(esquema('Violeta',(305,45),(300,14),(350,32),(300,4),(300,9),tp=35))
print(esquema('Grafito',(255,8),(250,5),(195,34),(250,2),(250,5),tp=30))
# éxito y aviso (semánticos, iguales en las tres)
for n,(h,c) in (('Exito',(145,45)),('Aviso',(75,60))):
    print(n, 'claro', tono(h,c,40), tono(h,c,90), tono(h,c,10), 'oscuro', tono(h,c,80), tono(h,c,30), tono(h,c,90))
