#!/usr/bin/env python3
"""Original deterministic GLB and WAV generator; no external assets/network."""
import json, math, struct, sys, wave
from collections import defaultdict
from pathlib import Path
P=math.pi
out=Path(sys.argv[1]);out.mkdir(parents=True,exist_ok=True)
binbuf=bytearray(); views=[]; access=[]; meshes=[]; nodes=[]; materials=[]
def material(name,rgb,metal=0,rough=.6,alpha=1,em=None):
    m=dict(name=name,pbrMetallicRoughness=dict(baseColorFactor=[*rgb,alpha],metallicFactor=metal,roughnessFactor=rough),doubleSided=False)
    if alpha<1:m.update(alphaMode="BLEND",doubleSided=True)
    if em:m["emissiveFactor"]=em
    materials.append(m);return len(materials)-1
red=material("Crimson enamel",(.53,.025,.045),.35,.29)
silver=material("Brushed steel",(.62,.69,.73),.65,.31)
dark=material("Rubber and chassis",(.025,.035,.045),.1,.72)
glass=material("Blue smoked window",(.035,.12,.20),.35,.17)
white=material("Ivory paint",(.87,.84,.73),.05,.36)
lamp=material("Warm headlamp",(.96,.85,.55),0,.3,em=[1,.8,.4])
rail=material("Polished rail",(.43,.47,.50),.8,.26)
ballast=material("Crushed stone",(.23,.25,.26),0,.94)
wood=material("Sleeper timber",(.26,.15,.075),0,.88)
grass=material("Meadow",(.16,.34,.10),0,.95)
rock=material("Granite",(.30,.29,.26),0,.93)
pine=material("Pine",(.035,.17,.07),0,.9)
plaster=material("Warm plaster",(.68,.61,.45),0,.78)
roof=material("Clay roof",(.41,.11,.055),0,.8)
road=material("Asphalt",(.085,.095,.10),0,.95)
concrete=material("Platform stone",(.52,.54,.52),0,.8)
water=material("Ocean",(.025,.24,.34),.15,.22,.32)
tube=material("Subsea glazing",(.22,.60,.70),.05,.13,.16)
cloud=material("Cloud",(.92,.94,.96),0,.98)
coral=material("Coral",(.66,.22,.18),0,.85)
gold=material("Platform marking",(.95,.63,.035),0,.65)
def append(vals,typ,count,mins=None,maxs=None):
    while len(binbuf)%4:binbuf.append(0)
    off=len(binbuf);binbuf.extend(struct.pack("<"+"f"*len(vals),*vals))
    views.append(dict(buffer=0,byteOffset=off,byteLength=len(vals)*4,target=34962))
    a=dict(bufferView=len(views)-1,componentType=5126,count=count,type=typ)
    if mins is not None:a.update(min=mins,max=maxs)
    access.append(a);return len(access)-1
def sub(a,b):return tuple(x-y for x,y in zip(a,b))
def cross(a,b):return (a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0])
class Mesh:
    def __init__(self):self.parts=defaultdict(lambda:([],[]))
    def tri(self,m,a,b,c):
        n=cross(sub(b,a),sub(c,a));l=math.sqrt(sum(x*x for x in n))
        if l<1e-8:return
        ps,ns=self.parts[m];n=tuple(x/l for x in n)
        for p in (a,b,c):ps.extend(p);ns.extend(n)
    def quad(self,m,a,b,c,d):self.tri(m,a,b,c);self.tri(m,a,c,d)
    def box(self,m,x,y,z,w,h,d):
        p=[(x+sx*w/2,y+sy*h/2,z+sz*d/2) for sx,sy,sz in [(-1,-1,-1),(1,-1,-1),(1,1,-1),(-1,1,-1),(-1,-1,1),(1,-1,1),(1,1,1),(-1,1,1)]]
        for a,b,c,d in [(0,3,2,1),(4,5,6,7),(0,4,7,3),(1,2,6,5),(0,1,5,4),(3,7,6,2)]:self.quad(m,p[a],p[b],p[c],p[d])
    def ring(self,m,x,y,z,r,h,top=0,n=12):
        for i in range(n):
            a=2*P*i/n;b=2*P*(i+1)/n
            p=(x+r*math.cos(a),y,z+r*math.sin(a));q=(x+r*math.cos(b),y,z+r*math.sin(b))
            u=(x+top*math.cos(a),y+h,z+top*math.sin(a));v=(x+top*math.cos(b),y+h,z+top*math.sin(b))
            self.quad(m,p,u,v,q)
    def ellipsoid(self,m,x,y,z,rx,ry,rz,n=12,k=6):
        def p(i,j):
            a=P*i/k;b=2*P*j/n
            return (x+rx*math.sin(a)*math.cos(b),y+ry*math.cos(a),z+rz*math.sin(a)*math.sin(b))
        for i in range(k):
            for j in range(n):self.quad(m,p(i,j),p(i,j+1),p(i+1,j+1),p(i+1,j))
    def finish(self,name):
        prim=[]
        for m,(ps,ns) in sorted(self.parts.items()):
            if not ps:continue
            lo=[min(ps[i::3]) for i in range(3)];hi=[max(ps[i::3]) for i in range(3)]
            prim.append(dict(attributes=dict(POSITION=append(ps,"VEC3",len(ps)//3,lo,hi),NORMAL=append(ns,"VEC3",len(ns)//3)),material=m))
        meshes.append(dict(name=name,primitives=prim));return len(meshes)-1
def node(name,mesh):
    nodes.append(dict(name=name,mesh=mesh));return len(nodes)-1
def elev(z):
    u=max(0,min(1,(z-94)/36));return 3-10*u*u*(3-2*u)
world=Mesh()
# Continuous track, sleepers and clearance. World geometry segmented by journey.
for z in range(-20,181):
    a=elev(z);b=elev(z+1)
    for x,w,m,y in [(0,1.8,ballast,-.22),(-.47,.07,rail,-.03),(.47,.07,rail,-.03)]:
        h=.25 if m==ballast else .07
        p=(x-w/2,a+y,z);q=(x+w/2,a+y,z);r=(x+w/2,b+y,z+1);s=(x-w/2,b+y,z+1)
        world.quad(m,p,s,r,q)
        world.quad(m,p,(p[0],p[1]-h,p[2]),(s[0],s[1]-h,s[2]),s)
        world.quad(m,q,r,(r[0],r[1]-h,r[2]),(q[0],q[1]-h,q[2]))
    world.box(wood,0,a-.13,z+.45,1.48,.11,.15)
    if z%4==0:world.box(concrete,0,(a-11)/2-.25,z,.65,a+11,.72)
# Continuous countryside / marine bed. No obstructing geometry on route.
for z in range(-24,192,4):
    for x in range(-40,40,4):
        def ground(xx,zz):
            if zz>=100:return -11.7+1.2*math.sin(xx*.17+zz*.1)
            return min(elev(zz)-.85,1.2+.7*math.sin(xx*.19+zz*.15))
        m=grass if z<100 else rock
        world.quad(m,(x,ground(x,z),z),(x,ground(x,z+4),z+4),(x+4,ground(x+4,z+4),z+4),(x+4,ground(x+4,z),z))
# Platform and station canopy with pillars, markings, benches.
world.box(concrete,-2.5,2.64,1,3.0,.48,21)
world.box(gold,-1.1,2.90,1,.13,.045,21)
world.box(silver,-3.0,5.5,1,4.4,.18,22)
for z in range(-8,12,4):
    world.box(silver,-4.6,4.18,z,.17,2.65,.17)
    world.box(dark,-3.6,3.17,z,1.0,.12,.55)
    world.box(silver,-3.6,3.03,z,.12,.22,.45)
world.box(plaster,-7,3.8,1,4.2,4.0,11)
world.box(glass,-4.85,4.1,1,.05,2,7)
# City streets and diverse high-rises with window bands.
for i in range(7):
    z=12+i*5
    for side in (-1,1):
        x=side*(9+2*math.sin(i*2.1));h=6+9*(.5+.5*math.sin(i*1.7+side))
        world.box(concrete,x,1+h/2,z,4.2,h,4.1)
        for f in range(1,int(h)):
            world.box(glass,x,1+f,z,4.25,.34,4.15)
        world.box(silver,x,1+h,z,4.4,.22,4.3)
world.box(road,5,1.9,23,4.1,.06,45)
for z in range(4,45,3):world.box(white,5,1.95,z,.09,.015,1.3)
# Village houses, hillside silhouettes, trees.
for i in range(12):
    z=43+i*3.4;x=(-1 if i%2 else 1)*(5.8+2.4*math.sin(i*2))
    world.box(plaster,x,2.55,z,2.8,2.0,2.6)
    a=(x-1.6,3.55,z-1.5);b=(x+1.6,3.55,z-1.5);c=(x+1.6,3.55,z+1.5);d=(x-1.6,3.55,z+1.5);u=(x,4.65,z-1.5);v=(x,4.65,z+1.5)
    world.quad(roof,a,d,v,u);world.quad(roof,b,u,v,c);world.tri(plaster,a,u,b);world.tri(plaster,d,c,v)
    world.box(glass,x,2.8,z+1.31,.9,.65,.04)
for i in range(42):
    z=35+i*1.45;x=(-1 if i%2 else 1)*(12+6*math.sin(i*2.4));h=3+2*(.5+.5*math.sin(i*1.9))
    world.ring(wood,x,1.5,z,.14,h*.55,.09)
    for j in range(3):world.ring(pine,x,1.5+h*(.2+j*.2),z,h*(.28-j*.06),h*.48)
for i in range(10):
    x=(-1 if i%2 else 1)*(25+5*math.sin(i*2.2));z=39+i*6
    world.ring(rock,x,0,z,13,13+8*math.sin(i*1.2),1.2,9)
# Fountain plaza: basin and original decorative water jets.
world.box(concrete,-7,2.05,78,9,.25,9)
world.ring(silver,-7,2.2,78,3.3,.38,3.1,32)
world.ellipsoid(water,-7,2.58,78,3.05,.06,3.05,24,4)
jets=Mesh()
for i in range(12):
    a=2*P*i/12
    for j in range(8):
        t=j/7;rad=.45+2*t
        jets.ellipsoid(water,rad*math.cos(a),2.0*4*t*(1-t),rad*math.sin(a),.075,.1,.075,6,4)
# Ocean surface / open glass passage. One material batch for each.
world.box(water,0,0,145,78,.06,88)
for z in range(106,177):
    if elev(z)>-.5:continue
    y=elev(z)
    for j in range(16):
        a=j*P/16;b=(j+1)*P/16
        def p(t,zz):return (1.75*math.cos(t),elev(zz)+.2+2.8*math.sin(t),zz)
        world.quad(tube,p(a,z),p(b,z),p(b,z+1),p(a,z+1))
        if z%4==0:
            world.quad(silver,p(a,z),p(b,z),p(b,z+.12),p(a,z+.12))
    if z%5==0:
        for side in (-1,1):
            x=side*(5+1.5*math.sin(z))
            for j in range(3):world.ring(coral,x+j*.4,-11.3,z,.24,1.0+j*.45,.08,7)
# Destination lit platform, separated from main track.
world.box(concrete,-2.6,-7.28,165,3.0,.4,11)
world.box(lamp,-1.1,-7.05,165,.12,.04,11)
node("JourneyWorld",world.finish("Original landscape and rail"))
node("FountainJets",jets.finish("Fountain jets"))
clouds=Mesh()
for i in range(6):
    clouds.ellipsoid(cloud,-22+9*i,19+2*math.sin(i),20+10*i,6,1.4,3,12,6)
node("CloudBank",clouds.finish("Cloud bank"))
fish=Mesh()
fish.ellipsoid(silver,0,0,0,.65,.24,.18,12,6)
fish.tri(coral,(-.50,0,0),(-.92,.28,0),(-.92,-.28,0))
fish.tri(coral,(-.50,0,.02),(-.92,-.28,.02),(-.92,.28,.02))
fish.ellipsoid(dark,.4,.06,.155,.055,.055,.025,8,4)
fishmesh=fish.finish("Original small fish")
for i in range(8):node("Fish"+str(i),fishmesh)
# Rounded aerodynamic cross sections with tapered cab ends; each car is an instanced node.
def train(lead):
    m=Mesh()
    zs=[-1.85,-1.67,-1.35,.9,1.45,1.78,1.9]
    scales=[.90,1,1,1,.96,.76,.35] if lead else [.9,1,1,1,1,1,.9]
    def p(i,j):
        a=2*P*j/24
        def r(v):return math.copysign(abs(v)**.45,v)
        return (.61*r(math.cos(a))*scales[i],1.05+.62*r(math.sin(a))*(.8+.2*scales[i]),zs[i])
    for i in range(len(zs)-1):
        for j in range(24):m.quad(red,p(i,j),p(i,j+1),p(i+1,j+1),p(i+1,j))
    for j in range(24):
        m.tri(red,(0,1.05,zs[0]),p(0,j+1),p(0,j));m.tri(red,(0,1.05,zs[-1]),p(len(zs)-1,j),p(len(zs)-1,j+1))
    m.box(dark,0,.35,0,1.12,.24,3.6)
    for x in (-.615,.615):
        m.box(white,x,.83,-.17,.025,.13,2.95)
        for z in (-1.16,-.62,-.08,.46,.99):
            m.box(glass,x,1.22,z,.024,.30,.40)
        for z in (-1.4,1.24):
            m.box(silver,x,.99,z,.026,.7,.24)
    if lead:
        m.box(glass,0,1.27,1.72,.62,.27,.04)
        for x in (-.23,.23):m.box(lamp,x,.87,1.82,.14,.12,.055)
        m.box(silver,0,1.75,-.35,.55,.12,.65)
    for z in (-1.18,-.84,.84,1.18):
        for x in (-.49,.49):
            m.ellipsoid(dark,x,.23,z,.115,.23,.23,12,6)
            m.ellipsoid(silver,x*1.17,.23,z,.045,.13,.13,12,6)
    return m.finish("Driving car" if lead else "Passenger coach")
lead=train(True);coach=train(False)
for i in range(4):node("Train"+str(i),lead if i==0 else coach)
doc=dict(asset=dict(version="2.0",generator="TechWadh original flagship generator"),scene=0,scenes=[dict(nodes=list(range(len(nodes))))],nodes=nodes,meshes=meshes,materials=materials,buffers=[dict(byteLength=len(binbuf))],bufferViews=views,accessors=access)
j=json.dumps(doc,separators=(",",":")).encode();j+=b" "*((-len(j))%4)
while len(binbuf)%4:binbuf.append(0)
glb=struct.pack("<III",0x46546c67,2,12+8+len(j)+8+len(binbuf))+struct.pack("<II",len(j),0x4e4f534a)+j+struct.pack("<II",len(binbuf),0x004e4942)+binbuf
assert len(glb)<18_000_000 and len(nodes)==15 and all(a["count"]%3==0 for a in access)
(out/"flagship.glb").write_bytes(glb)
# Original generated audio; band-limited cyclic noise with separate harmonic layers.
rate=24000
def noise(i):
    n=(i*1664525+1013904223)&0xffffffff
    n=((n^(n>>13))*1274126177)&0xffffffff
    return ((n>>8)&65535)/32767.5-1
def band(i,step):
    length=rate*4//step
    q=i//step;f=(i%step)/step
    f=f*f*(3-2*f)
    return noise(q%length)*(1-f)+noise((q+1)%length)*f
for name,duration in [("horn",1.35),("bell",.9),("rolling",4.0)]:
    samples=[]
    for i in range(int(rate*duration)):
        t=i/rate
        env=min(1,t/.065)*min(1,(duration-t)/.19)
        if name=="horn":
            # Layered air-horn harmonics and a short breath transient.
            y=0
            for f,g in [(220,.22),(277.18,.16),(329.63,.12)]:
                p=2*P*f*t+.07*math.sin(2*P*3.5*t)
                y+=g*(math.sin(p)+.24*math.sin(2*p)+.13*math.sin(3*p))
            y+=.035*band(i,8)
        elif name=="bell":
            y=.32*math.sin(2*P*784*t)*math.exp(-t*5)+.17*math.sin(2*P*1175*t)*math.exp(-t*8)
        else:
            env=1.0
            motor=.13*math.sin(2*P*74*t)+.08*math.sin(2*P*148*t)+.038*math.sin(2*P*222*t)
            rumble=.18*band(i,48)+.09*band(i,12)+.038*band(i,4)
            phase=(t*5)%1.0
            p2=(phase+.27)%1.0
            envelope=math.exp(-phase*26)*(1-math.exp(-phase*190))+.56*math.exp(-p2*36)*(1-math.exp(-p2*210))
            strike=envelope*(.16*band(i,5)+.095*math.sin(2*P*745*t)+.055*math.sin(2*P*1180*t))
            y=motor+rumble+strike
        samples.append(int(max(-.94,min(.94,y*env))*32760))
    assert len(samples)==int(rate*duration)
    assert 2000<max(abs(x) for x in samples)<31000
    if name=="rolling":assert abs(samples[0]-samples[-1])<3000
    with wave.open(str(out/(name+".wav")),"wb") as f:
        f.setparams((1,2,rate,0,"NONE","not compressed"))
        f.writeframes(struct.pack("<"+"h"*len(samples),*samples))
print("Flagship GLB generated:",len(glb),"bytes;",len(meshes),"meshes,",len(materials),"PBR materials")
