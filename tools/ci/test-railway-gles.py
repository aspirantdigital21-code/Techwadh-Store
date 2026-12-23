#!/usr/bin/env python3
"""Compile/link the exact Kotlin-embedded railway GLSL on a real headless GLES3 driver."""
import ctypes as C
import ctypes.util
import os
import pathlib
import re

os.environ.setdefault("EGL_PLATFORM", "surfaceless")
os.environ.setdefault("LIBGL_ALWAYS_SOFTWARE", "1")
E = C.CDLL("libEGL.so.1")
G = C.CDLL("libGLESv2.so.2")
P = C.c_void_p
I = C.c_int
U = C.c_uint
F = C.c_float

def bind(lib, name, ret, *args):
    fn = getattr(lib, name)
    fn.restype = ret
    fn.argtypes = args
    return fn

display = bind(E, "eglGetDisplay", P, P)(None)
assert display, "No EGL display"
major, minor = I(), I()
assert bind(E, "eglInitialize", U, P, C.POINTER(I), C.POINTER(I))(display,C.byref(major),C.byref(minor))
assert bind(E,"eglBindAPI",U,U)(0x30A0)
attrs=(I*13)(0x3033,1,0x3040,0x40,0x3024,8,0x3023,8,0x3022,8,0x3025,16,0x3038)
config=P(); count=I()
assert bind(E,"eglChooseConfig",U,P,C.POINTER(I),C.POINTER(P),I,C.POINTER(I))(display,attrs,C.byref(config),1,C.byref(count)) and count.value
surface=bind(E,"eglCreatePbufferSurface",P,P,P,C.POINTER(I))(display,config,(I*5)(0x3057,16,0x3056,16,0x3038))
ctx=bind(E,"eglCreateContext",P,P,P,P,C.POINTER(I))(display,config,None,(I*3)(0x3098,3,0x3038))
assert surface and ctx
assert bind(E,"eglMakeCurrent",U,P,P,P,P)(display,surface,surface,ctx)
getstr=bind(G,"glGetString",C.c_char_p,U)
print("GLES:",getstr(0x1F02),"Renderer:",getstr(0x1F01),flush=True)
assert b"OpenGL ES 3" in getstr(0x1F02)
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/RailwayPainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==2, "Expected exact vertex and fragment shader source"
def compile_shader(kind,src):
    shader=bind(G,"glCreateShader",U,U)(kind)
    data=src.encode(); ptr=C.c_char_p(data)
    bind(G,"glShaderSource",None,U,I,C.POINTER(C.c_char_p),C.POINTER(I))(shader,1,C.byref(ptr),None)
    bind(G,"glCompileShader",None,U)(shader)
    status=I()
    bind(G,"glGetShaderiv",None,U,U,C.POINTER(I))(shader,0x8B81,C.byref(status))
    log=C.create_string_buffer(16384)
    bind(G,"glGetShaderInfoLog",None,U,I,C.POINTER(I),P)(shader,len(log),None,log)
    assert status.value,log.value.decode()
    return shader
vs=compile_shader(0x8B31,shaders[0]); fs=compile_shader(0x8B30,shaders[1])
prog=bind(G,"glCreateProgram",U)()
for sh in (vs,fs):bind(G,"glAttachShader",None,U,U)(prog,sh)
bind(G,"glLinkProgram",None,U)(prog)
status=I()
bind(G,"glGetProgramiv",None,U,U,C.POINTER(I))(prog,0x8B82,C.byref(status))
log=C.create_string_buffer(16384)
bind(G,"glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(prog,len(log),None,log)
assert status.value,log.value.decode()
bind(G,"glUseProgram",None,U)(prog)
loc=bind(G,"glGetUniformLocation",I,U,C.c_char_p)
for name in (b"uTerrain",b"uShift",b"uVP",b"uEye",b"uFog",b"uStyle"):
    assert loc(prog,name)>=0,name
bind(G,"glUniformMatrix4fv",None,I,I,C.c_ubyte,C.POINTER(F))(loc(prog,b"uVP"),1,0,(F*16)(1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1))
bind(G,"glUniform3f",None,I,F,F,F)(loc(prog,b"uEye"),0,0,2)
bind(G,"glUniform3f",None,I,F,F,F)(loc(prog,b"uFog"),0,0,0)
bind(G,"glUniform1i",None,I,I)(loc(prog,b"uStyle"),0)
vao=U();vbo=U()
bind(G,"glGenVertexArrays",None,I,C.POINTER(U))(1,C.byref(vao))
bind(G,"glBindVertexArray",None,U)(vao)
bind(G,"glGenBuffers",None,I,C.POINTER(U))(1,C.byref(vbo))
bind(G,"glBindBuffer",None,U,U)(0x8892,vbo)
verts=(F*9)(-1,-1,0,3,-1,0,-1,3,0)
bind(G,"glBufferData",None,U,C.c_ssize_t,P,U)(0x8892,C.sizeof(verts),verts,0x88E4)
bind(G,"glVertexAttribPointer",None,U,I,U,C.c_ubyte,I,P)(0,3,0x1406,0,0,None)
bind(G,"glEnableVertexAttribArray",None,U)(0)
attr=bind(G,"glVertexAttrib4f",None,U,F,F,F,F)
attr(1,0,0,1,0)
for i in range(4):attr(i+2,*[float(i==j) for j in range(4)])
attr(6,0.8,0.3,0.15,1);attr(7,0.2,0.8,0.3,1)
bind(G,"glViewport",None,I,I,I,I)(0,0,16,16)
pixels=[]
for terrain in (0,1):
    bind(G,"glUniform1i",None,I,I)(loc(prog,b"uTerrain"),terrain)
    bind(G,"glClearColor",None,F,F,F,F)(0,0,0,1)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(4,0,3)
    pixel=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pixel)
    assert bind(G,"glGetError",U)()==0
    assert max(pixel[:3])>20, ("Black shader output",terrain,list(pixel))
    pixels.append(tuple(pixel))
assert pixels[0]!=pixels[1],pixels
print("PASS: both railway shader branches linked and rendered",pixels)
# New mechanical painter must retain a valid exact shader pair.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/MechanicalFountainPainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==2
vs=compile_shader(0x8B31,shaders[0]); fs=compile_shader(0x8B30,shaders[1])
prog=bind(G,"glCreateProgram",U)()
for sh in (vs,fs):bind(G,"glAttachShader",None,U,U)(prog,sh)
bind(G,"glLinkProgram",None,U)(prog)
status=I()
bind(G,"glGetProgramiv",None,U,U,C.POINTER(I))(prog,0x8B82,C.byref(status))
log=C.create_string_buffer(16384)
bind(G,"glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(prog,len(log),None,log)
assert status.value,log.value.decode()
bind(G,"glUseProgram",None,U)(prog)
loc=bind(G,"glGetUniformLocation",I,U,C.c_char_p)
for name in (b"uTerrain",b"uShift",b"uVP",b"uEye",b"uFog",b"uStyle"):
    assert loc(prog,name)>=0,name
bind(G,"glUniformMatrix4fv",None,I,I,C.c_ubyte,C.POINTER(F))(loc(prog,b"uVP"),1,0,(F*16)(1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1))
bind(G,"glUniform3f",None,I,F,F,F)(loc(prog,b"uEye"),0,0,2)
bind(G,"glUniform3f",None,I,F,F,F)(loc(prog,b"uFog"),0,0,0)
bind(G,"glUniform1i",None,I,I)(loc(prog,b"uStyle"),0)
vao=U();vbo=U()
bind(G,"glGenVertexArrays",None,I,C.POINTER(U))(1,C.byref(vao))
bind(G,"glBindVertexArray",None,U)(vao)
bind(G,"glGenBuffers",None,I,C.POINTER(U))(1,C.byref(vbo))
bind(G,"glBindBuffer",None,U,U)(0x8892,vbo)
verts=(F*9)(-1,-1,0,3,-1,0,-1,3,0)
bind(G,"glBufferData",None,U,C.c_ssize_t,P,U)(0x8892,C.sizeof(verts),verts,0x88E4)
bind(G,"glVertexAttribPointer",None,U,I,U,C.c_ubyte,I,P)(0,3,0x1406,0,0,None)
bind(G,"glEnableVertexAttribArray",None,U)(0)
attr=bind(G,"glVertexAttrib4f",None,U,F,F,F,F)
attr(1,0,0,1,0)
for i in range(4):attr(i+2,*[float(i==j) for j in range(4)])
attr(6,0.8,0.3,0.15,1);attr(7,0.2,0.8,0.3,1)
bind(G,"glViewport",None,I,I,I,I)(0,0,16,16)
pixels=[]
for terrain in (0,1):
    bind(G,"glUniform1i",None,I,I)(loc(prog,b"uTerrain"),terrain)
    bind(G,"glClearColor",None,F,F,F,F)(0,0,0,1)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(4,0,3)
    pixel=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pixel)
    assert bind(G,"glGetError",U)()==0
    assert max(pixel[:3])>20, ("Black shader output",terrain,list(pixel))
    pixels.append(tuple(pixel))
assert pixels[0]!=pixels[1],pixels
print("PASS: mechanical fountain shader linked and rendered")
# New mechanical painter must retain a valid exact shader pair.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/StackPainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==2
vs=compile_shader(0x8B31,shaders[0]); fs=compile_shader(0x8B30,shaders[1])
prog=bind(G,"glCreateProgram",U)()
for sh in (vs,fs):bind(G,"glAttachShader",None,U,U)(prog,sh)
bind(G,"glLinkProgram",None,U)(prog)
status=I()
bind(G,"glGetProgramiv",None,U,U,C.POINTER(I))(prog,0x8B82,C.byref(status))
log=C.create_string_buffer(16384)
bind(G,"glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(prog,len(log),None,log)
assert status.value,log.value.decode()
bind(G,"glUseProgram",None,U)(prog)
loc=bind(G,"glGetUniformLocation",I,U,C.c_char_p)
for name in (b"uTerrain",b"uShift",b"uVP",b"uEye",b"uFog",b"uStyle"):
    assert loc(prog,name)>=0,name
bind(G,"glUniformMatrix4fv",None,I,I,C.c_ubyte,C.POINTER(F))(loc(prog,b"uVP"),1,0,(F*16)(1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1))
bind(G,"glUniform3f",None,I,F,F,F)(loc(prog,b"uEye"),0,0,2)
bind(G,"glUniform3f",None,I,F,F,F)(loc(prog,b"uFog"),0,0,0)
bind(G,"glUniform1i",None,I,I)(loc(prog,b"uStyle"),0)
vao=U();vbo=U()
bind(G,"glGenVertexArrays",None,I,C.POINTER(U))(1,C.byref(vao))
bind(G,"glBindVertexArray",None,U)(vao)
bind(G,"glGenBuffers",None,I,C.POINTER(U))(1,C.byref(vbo))
bind(G,"glBindBuffer",None,U,U)(0x8892,vbo)
verts=(F*9)(-1,-1,0,3,-1,0,-1,3,0)
bind(G,"glBufferData",None,U,C.c_ssize_t,P,U)(0x8892,C.sizeof(verts),verts,0x88E4)
bind(G,"glVertexAttribPointer",None,U,I,U,C.c_ubyte,I,P)(0,3,0x1406,0,0,None)
bind(G,"glEnableVertexAttribArray",None,U)(0)
attr=bind(G,"glVertexAttrib4f",None,U,F,F,F,F)
attr(1,0,0,1,0)
for i in range(4):attr(i+2,*[float(i==j) for j in range(4)])
attr(6,0.8,0.3,0.15,1);attr(7,0.2,0.8,0.3,1)
bind(G,"glViewport",None,I,I,I,I)(0,0,16,16)
pixels=[]
for terrain in (0,1):
    bind(G,"glUniform1i",None,I,I)(loc(prog,b"uTerrain"),terrain)
    bind(G,"glClearColor",None,F,F,F,F)(0,0,0,1)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(4,0,3)
    pixel=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pixel)
    assert bind(G,"glGetError",U)()==0
    assert max(pixel[:3])>20, ("Black shader output",terrain,list(pixel))
    pixels.append(tuple(pixel))
assert pixels[0]!=pixels[1],pixels
print("PASS: stack game shader linked and rendered")
# Test the exact new fountain shaders with constant instance attributes.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/FountainPainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==2
vs=compile_shader(0x8B31,shaders[0]);fs=compile_shader(0x8B30,shaders[1])
prog=bind(G,"glCreateProgram",U)()
for sh in (vs,fs):bind(G,"glAttachShader",None,U,U)(prog,sh)
bind(G,"glLinkProgram",None,U)(prog)
bind(G,"glGetProgramiv",None,U,U,C.POINTER(I))(prog,0x8B82,C.byref(status))
bind(G,"glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(prog,len(log),None,log)
assert status.value,log.value.decode()
bind(G,"glUseProgram",None,U)(prog)
bind(G,"glDisableVertexAttribArray",None,U)(0)
attr(0,0,4.45,.8,.8)
bind(G,"glUniform2f",None,I,F,F)(loc(prog,b"uView"),1,1)
bind(G,"glUniform3f",None,I,F,F,F)(loc(prog,b"uA"),.3,.8,.6)
bind(G,"glUniform3f",None,I,F,F,F)(loc(prog,b"uB"),.8,.3,.2)
bind(G,"glUniform1i",None,I,I)(loc(prog,b"uStyle"),0)
for kind in (0,1):
    attr(1,0,.5,kind,0)
    bind(G,"glClearColor",None,F,F,F,F)(0,0,0,1)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(5,0,4)
    pixel=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pixel)
    assert bind(G,"glGetError",U)()==0
    assert max(pixel[:3])>20,("Black fountain shader output",kind,list(pixel))
print("PASS: fountain plate and sphere shader branches rendered")
# Fractal exact shader: real pixel readback at shallow, middle and deep zoom.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/FractalPainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==2
vs=compile_shader(0x8B31,shaders[0]);fs=compile_shader(0x8B30,shaders[1])
prog=bind(G,"glCreateProgram",U)()
for sh in (vs,fs):bind(G,"glAttachShader",None,U,U)(prog,sh)
bind(G,"glLinkProgram",None,U)(prog)
bind(G,"glGetProgramiv",None,U,U,C.POINTER(I))(prog,0x8B82,C.byref(status))
bind(G,"glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(prog,len(log),None,log)
assert status.value,log.value.decode()
bind(G,"glUseProgram",None,U)(prog)
# Exact orbit of c=i: 0,i,-1+i,-i, then repeat from index 2.
bind(G,"glUniform2fv",None,I,I,C.POINTER(F))(loc(prog,b"uOrbit[0]"),5,(F*10)(0,0,0,1,-1,1,0,-1,0,0))
for name,value in [(b"uPre",2),(b"uSize",4),(b"uStyle",0)]:
    bind(G,"glUniform1i",None,I,I)(loc(prog,name),value)
bind(G,"glUniform2f",None,I,F,F)(loc(prog,b"uOffset"),0,0)
for name,color in [(b"uA",(.2,.9,.6)),(b"uB",(.6,.2,.9)),(b"uBg",(.02,.03,.05))]:
    bind(G,"glUniform3f",None,I,F,F,F)(loc(prog,name),*color)
bind(G,"glUniform1f",None,I,F)(loc(prog,b"uAspect"),.5625)
bind(G,"glUniform1f",None,I,F)(loc(prog,b"uPhase"),.2)
images=[]
for depth in (0,12,24):
    bind(G,"glUniform1f",None,I,F)(loc(prog,b"uSpan"),5.6*10.0**-depth)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(5,0,4)
    pix=(C.c_ubyte*(16*16*4))()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(0,0,16,16,0x1908,0x1401,pix)
    assert bind(G,"glGetError",U)()==0
    image=bytes(pix)
    colors={image[i:i+3] for i in range(0,len(image),4)}
    assert len(colors)>8,("Collapsed fractal",depth,len(colors))
    images.append(image)
    print("PASS: fractal depth",depth,"distinct colors",len(colors))
assert len(set(images))==3

# Cinematic fractal: exact runtime shader and high-precision route data.
import math
from decimal import Decimal, localcontext
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/CinematicFractalPainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==2
vs=compile_shader(0x8B31,shaders[0]);fs=compile_shader(0x8B30,shaders[1])
prog=bind(G,"glCreateProgram",U)()
for sh in (vs,fs):bind(G,"glAttachShader",None,U,U)(prog,sh)
bind(G,"glLinkProgram",None,U)(prog)
bind(G,"glGetProgramiv",None,U,U,C.POINTER(I))(prog,0x8B82,C.byref(status))
bind(G,"glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(prog,len(log),None,log)
assert status.value,log.value.decode()
# Higher resolution than the legacy smoke pbuffer, for geometry/detail checks.
W,H=64,112
large=bind(E,"eglCreatePbufferSurface",P,P,P,C.POINTER(I))(display,config,(I*5)(0x3057,W,0x3056,H,0x3038))
assert large and bind(E,"eglMakeCurrent",U,P,P,P,P)(display,large,large,ctx)
bind(G,"glUseProgram",None,U)(prog)
bind(G,"glViewport",None,I,I,I,I)(0,0,W,H)
uniform_i=bind(G,"glUniform1i",None,I,I)
uniform_f=bind(G,"glUniform1f",None,I,F)
uniform_2=bind(G,"glUniform2f",None,I,F,F)
uniform_3=bind(G,"glUniform3f",None,I,F,F,F)
for name,value in [(b"uOrbit",0),(b"uStyle",0)]:uniform_i(loc(prog,name),value)
for name,value in [(b"uAspect",W/H),(b"uMirror",1),(b"uAngle",0),(b"uPhase",.2),(b"uOpacity",1)]:uniform_f(loc(prog,name),value)
for name,c in [(b"uA",(.2,.9,.6)),(b"uB",(.6,.2,.9)),(b"uBg",(.02,.03,.05))]:uniform_3(loc(prog,name),*c)
routes=re.findall(r'Route\("([^"]+)","([^"]+)",([.\d]+),data\("""(.*?)"""\)(?:,([12]))?\)',pathlib.Path("engine-core/src/main/kotlin/com/techwadh/engine/FractalRoutes.kt").read_text(),re.S)
assert len(routes)==5
tex=U()
bind(G,"glGenTextures",None,I,C.POINTER(U))(1,C.byref(tex))
bind(G,"glActiveTexture",None,U)(0x84C0)
bind(G,"glBindTexture",None,U,U)(0x0DE1,tex.value)
for name in (0x2800,0x2801):bind(G,"glTexParameteri",None,U,U,I)(0x0DE1,name,0x2600)
for index,(re0,im0,initial,raw,mode) in enumerate(routes):
    family=int(mode or 0)
    uniform_i(loc(prog,b"uFamily"),family)
    points=[0.0,0.0]
    with localcontext() as mc:
        mc.prec=80
        cr,ci=Decimal(re0),Decimal(im0)
        x=y=Decimal(0)
        for i in range(2400):
            if family==2:x,y=x*(x*x-3*y*y)+cr,y*(3*x*x-y*y)+ci
            elif family==1:x,y=x*x-y*y+cr,2*abs(x*y)+ci
            else:x,y=x*x-y*y+cr,2*x*y+ci
            points.extend((float(x),float(y)))
            if x*x+y*y>256:break
    n=len(points)//2
    points.extend([0.0]*(6144-len(points)))
    bind(G,"glTexImage2D",None,U,I,I,I,I,I,U,U,P)(0x0DE1,0,0x8230,1024,3,0,0x8227,0x1406,(F*6144)(*points))
    uniform_i(loc(prog,b"uSize"),n)
    initial=float(initial)
    offsets=[float(x) for x in re.split(r"[,\s]+",raw.strip())]
    assert len(offsets)==58
    hashes=set()
    for depth in (6,12,20,26):
        span=5.6*10**-depth
        level=(depth-math.log10(5.6/initial))/math.log10(8)
        q=max(0,min(28,level));k=min(27,int(q));t=q-k;t=t*t*(3-2*t)
        ss=initial/8**k
        ox=(offsets[2*k]*ss*(1-t)+offsets[2*k+2]*ss/8*t)/span
        oy=(offsets[2*k+1]*ss*(1-t)+offsets[2*k+3]*ss/8*t)/span
        uniform_i(loc(prog,b"uLimit"),min(2400,round(450+75*max(0,level))))
        uniform_f(loc(prog,b"uSpan"),span);uniform_2(loc(prog,b"uOffset"),ox,oy)
        bind(G,"glClear",None,U)(0x4000)
        bind(G,"glDrawArrays",None,U,I,I)(5,0,4)
        pix=(C.c_ubyte*(W*H*4))()
        bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(0,0,W,H,0x1908,0x1401,pix)
        assert bind(G,"glGetError",U)()==0
        pixels=bytes(pix)
        rgb=[pixels[i:i+3] for i in range(0,len(pixels),4)]
        edges=sum(sum(abs(a-b) for a,b in zip(rgb[i],rgb[i-1]))>45 for i in range(len(rgb)) if i%W)
        assert len(set(rgb))>(60 if family==0 else 24) and edges>W*H*(.08 if family==0 else .015),("Sparse cinematic fractal",index,depth,len(set(rgb)),edges)
        hashes.add(pixels)
        print("PASS: cinematic route",index,"depth",depth,"colors",len(set(rgb)),"horizontal edge fraction",round(edges/(W*H),3),flush=True)
    assert len(hashes)==4
bind(G,"glDeleteTextures",None,I,C.POINTER(U))(1,C.byref(tex))
assert bind(E,"eglMakeCurrent",U,P,P,P,P)(display,surface,surface,ctx)
bind(E,"eglDestroySurface",U,P,P)(display,large)

# Exact native game HUD shader pair; geometry shader has a separate pixel-readback above.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/StackHud.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==2
vs=compile_shader(0x8B31,shaders[0]);fs=compile_shader(0x8B30,shaders[1])
hud=bind(G,"glCreateProgram",U)()
for sh in (vs,fs):bind(G,"glAttachShader",None,U,U)(hud,sh)
bind(G,"glLinkProgram",None,U)(hud)
bind(G,"glGetProgramiv",None,U,U,C.POINTER(I))(hud,0x8B82,C.byref(status))
bind(G,"glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(hud,len(log),None,log)
assert status.value,log.value.decode()
# Check compact HUD's region placement, not just shader linkage.
bind(G,"glUseProgram",None,U)(hud)
bind(G,"glViewport",None,I,I,I,I)(0,0,16,16)
bind(G,"glDisable",None,U)(0x0B71)
bind(G,"glDisable",None,U)(0x0BE2)
ht=U()
bind(G,"glGenTextures",None,I,C.POINTER(U))(1,C.byref(ht))
bind(G,"glActiveTexture",None,U)(0x84C0)
bind(G,"glBindTexture",None,U,U)(0x0DE1,ht.value)
for pn in (0x2800,0x2801):bind(G,"glTexParameteri",None,U,U,I)(0x0DE1,pn,0x2600)
bind(G,"glTexImage2D",None,U,I,I,I,I,I,U,U,P)(0x0DE1,0,0x8058,1,1,0,0x1908,0x1401,(C.c_ubyte*4)(255,64,32,255))
bind(G,"glUniform1i",None,I,I)(loc(hud,b"image"),0)
bind(G,"glUniform2f",None,I,F,F)(loc(hud,b"uRegion"),.75,.25)
bind(G,"glClearColor",None,F,F,F,F)(0,0,0,1)
bind(G,"glClear",None,U)(0x4000)
bind(G,"glDrawArrays",None,U,I,I)(5,0,4)
top=(C.c_ubyte*4)();bottom=(C.c_ubyte*4)()
bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,14,1,1,0x1908,0x1401,top)
bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,2,1,1,0x1908,0x1401,bottom)
assert top[0]>240 and bottom[0]<5,(list(top),list(bottom))
assert bind(G,"glGetError",U)()==0
bind(G,"glDeleteTextures",None,I,C.POINTER(U))(1,C.byref(ht))
print("PASS: Stack Smash compact HUD region pixel readback")
# Original scenic landscape: compile exact shader and render every theme.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/StackScenery.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==2
vs=compile_shader(0x8B31,shaders[0]);fs=compile_shader(0x8B30,shaders[1])
scenic=bind(G,"glCreateProgram",U)()
for sh in (vs,fs):bind(G,"glAttachShader",None,U,U)(scenic,sh)
bind(G,"glLinkProgram",None,U)(scenic)
bind(G,"glGetProgramiv",None,U,U,C.POINTER(I))(scenic,0x8B82,C.byref(status))
bind(G,"glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(scenic,len(log),None,log)
assert status.value,log.value.decode()
bind(G,"glUseProgram",None,U)(scenic)
bind(G,"glViewport",None,I,I,I,I)(0,0,16,16)
bind(G,"glUniform1f",None,I,F)(loc(scenic,b"uAspect"),.56)
bind(G,"glUniform1f",None,I,F)(loc(scenic,b"uTime"),5)
bind(G,"glUniform1f",None,I,F)(loc(scenic,b"uHeight"),.3)
bind(G,"glDisable",None,U)(0x0B71)
scenes=[]
for theme in range(1,8):
    bind(G,"glUniform1i",None,I,I)(loc(scenic,b"uTheme"),theme)
    bind(G,"glDrawArrays",None,U,I,I)(5,0,4)
    pix=(C.c_ubyte*(16*16*4))()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(0,0,16,16,0x1908,0x1401,pix)
    assert bind(G,"glGetError",U)()==0
    rgb={bytes(pix[i:i+3]) for i in range(0,len(pix),4)}
    assert len(rgb)>16,("Flat scenic theme",theme,len(rgb))
    scenes.append(bytes(pix))
assert len(set(scenes))==7
print("PASS: all seven original scenic themes rendered")
# Exact Domino product shader, including mirror/floor/shadow passes.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/DominoPainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==2
vs=compile_shader(0x8B31,shaders[0]);fs=compile_shader(0x8B30,shaders[1])
domino=bind(G,"glCreateProgram",U)()
for sh in (vs,fs):bind(G,"glAttachShader",None,U,U)(domino,sh)
bind(G,"glLinkProgram",None,U)(domino)
bind(G,"glGetProgramiv",None,U,U,C.POINTER(I))(domino,0x8B82,C.byref(status))
bind(G,"glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(domino,len(log),None,log)
assert status.value,log.value.decode()
bind(G,"glUseProgram",None,U)(domino)
dvao=U();dvbo=U()
bind(G,"glGenVertexArrays",None,I,C.POINTER(U))(1,C.byref(dvao))
bind(G,"glBindVertexArray",None,U)(dvao)
bind(G,"glGenBuffers",None,I,C.POINTER(U))(1,C.byref(dvbo))
bind(G,"glBindBuffer",None,U,U)(0x8892,dvbo)
verts=(F*9)(-1,-1,0,3,-1,0,-1,3,0)
bind(G,"glBufferData",None,U,C.c_ssize_t,P,U)(0x8892,C.sizeof(verts),verts,0x88E4)
bind(G,"glVertexAttribPointer",None,U,I,U,C.c_ubyte,I,P)(0,3,0x1406,0,0,None)
bind(G,"glEnableVertexAttribArray",None,U)(0)
attr(1,0,0,1,0)
for i in range(4):attr(i+2,*[float(i==j) for j in range(4)])
attr(6,.8,.3,.15,1)
bind(G,"glUniformMatrix4fv",None,I,I,C.c_ubyte,C.POINTER(F))(loc(domino,b"uVP"),1,0,(F*16)(1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1))
bind(G,"glUniform3f",None,I,F,F,F)(loc(domino,b"uEye"),0,0,2)
bind(G,"glUniform1f",None,I,F)(loc(domino,b"uFloor"),0)
bind(G,"glUniform1i",None,I,I)(loc(domino,b"uStyle"),0)
dpixels=[]
for mode in range(4):
    bind(G,"glUniform1i",None,I,I)(loc(domino,b"uPass"),mode)
    bind(G,"glClearColor",None,F,F,F,F)(0,0,0,0)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(4,0,3)
    pix=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pix)
    assert bind(G,"glGetError",U)()==0
    assert max(pix[:3])>20,(mode,list(pix))
    dpixels.append(bytes(pix))
assert len(set(dpixels))>=3
print("PASS: legacy domino product shaders render all four passes")
# Test revised product shader, floor and color bleed branches as well.
bind(G,"glUniform1i",None,I,I)(loc(domino,b"uRevision"),2)
revised=[]
for mode in range(5):
    bind(G,"glUniform1i",None,I,I)(loc(domino,b"uPass"),mode)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(4,0,3)
    pix=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pix)
    assert bind(G,"glGetError",U)()==0
    assert max(pix[:3])>20,(mode,list(pix))
    revised.append(bytes(pix))
assert len(set(revised))>=3
# The default EGL pbuffer does not require destination alpha bits. With
# blending disabled, both floor revisions have identical RGB and readback
# alpha may be 255 for both. Exercise the same source-alpha blend as the
# Android painter and verify the actual RGB contribution on black.
assert revised[2][:3] == dpixels[2][:3], ("Unexpected floor RGB change", revised[2], dpixels[2])
bind(G,"glEnable",None,U)(0x0BE2)  # GL_BLEND
bind(G,"glBlendFunc",None,U,U)(0x0302,0x0303)  # SRC_ALPHA, ONE_MINUS_SRC_ALPHA
bind(G,"glUniform1i",None,I,I)(loc(domino,b"uPass"),2)
floor_pixels=[]
for revision,opacity in ((1,.79),(2,.92)):
    bind(G,"glUniform1i",None,I,I)(loc(domino,b"uRevision"),revision)
    bind(G,"glClearColor",None,F,F,F,F)(0,0,0,1)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(4,0,3)
    pix=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pix)
    assert bind(G,"glGetError",U)()==0
    expected=[round(c*opacity) for c in dpixels[2][:3]]
    assert all(abs(got-want)<=2 for got,want in zip(pix[:3],expected)), ("Incorrect floor blend",revision,list(pix),expected)
    floor_pixels.append(tuple(pix[:3]))
assert floor_pixels[1][0]>floor_pixels[0][0]+15, ("Expected increased floor opacity",floor_pixels)
bind(G,"glDisable",None,U)(0x0BE2)
print("PASS: legacy/revised floor source-alpha compositing",floor_pixels)
print("PASS: revised domino lighting, mirror, floor, shadow and color bleed branches")
# Exact new compression geometry/material and numeric overlay shaders.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/CompressionPainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==4
def compression_link(a,b):
    v=compile_shader(0x8B31,a);f=compile_shader(0x8B30,b)
    p=bind(G,"glCreateProgram",U)()
    for sh in (v,f):bind(G,"glAttachShader",None,U,U)(p,sh)
    bind(G,"glLinkProgram",None,U)(p)
    bind(G,"glGetProgramiv",None,U,U,C.POINTER(I))(p,0x8B82,C.byref(status))
    bind(G,"glGetProgramInfoLog",None,U,I,C.POINTER(I),P)(p,len(log),None,log)
    assert status.value,log.value.decode()
    return p
cp=compression_link(shaders[0],shaders[1]);ct=compression_link(shaders[2],shaders[3])
bind(G,"glUseProgram",None,U)(cp)
bind(G,"glBindVertexArray",None,U)(dvao)
bind(G,"glViewport",None,I,I,I,I)(0,0,16,16)
bind(G,"glUniform2f",None,I,F,F)(loc(cp,b"uMap"),1,1)
bind(G,"glUniform1i",None,I,I)(loc(cp,b"uStyle"),0)
bind(G,"glUniform1i",None,I,I)(loc(cp,b"uShape"),0)
attr(1,0,0,0,1);attr(2,.8,.4,.2,1);attr(3,0,0,0,1)
bind(G,"glEnable",None,U)(0x0BE2)
bind(G,"glBlendFunc",None,U,U)(0x0302,0x0303)
colors=[]
def compression_pixel():
    bind(G,"glClearColor",None,F,F,F,F)(0,0,0,1)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(4,0,3)
    pix=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pix)
    assert bind(G,"glGetError",U)()==0
    assert max(pix[:3])>10,list(pix)
    return tuple(pix[:3])
for material in range(6):
    bind(G,"glUniform1i",None,I,I)(loc(cp,b"uMaterial"),material)
    colors.append(compression_pixel())
assert len(set(colors))>=4,colors
for mode in (1,2,3,4,5):
    attr(3,mode,0,0,1);attr(1,.89 if mode==4 else 0,0,0,1)
    compression_pixel()
bind(G,"glDisable",None,U)(0x0BE2)
print("PASS: compression materials, sphere, trail, shards, ring and numeric texture shader link",colors)
# Compile and exercise the actual Odyssey native raycasting/overlay shader pair.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/OdysseyPainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==3
op=compression_link(shaders[0],shaders[1]);ot=compression_link(shaders[0],shaders[2])
bind(G,"glUseProgram",None,U)(op)
bind(G,"glBindVertexArray",None,U)(dvao)
bind(G,"glViewport",None,I,I,I,I)(0,0,16,16)
def oi(n,v):bind(G,"glUniform1i",None,I,I)(loc(op,n.encode()),v)
def of(n,v):bind(G,"glUniform1f",None,I,F)(loc(op,n.encode()),v)
def ov(n,x,y,z):bind(G,"glUniform3f",None,I,F,F,F)(loc(op,n.encode()),x,y,z)
for n,v in dict(uAspect=1.,uTime=0.,uPhase=0.,uNorm=1.,uSplit=0.,uRatio=.5).items():of(n,v)
for n,v in dict(uCut=0,uStage=0,uShape=0,uAnatomy=0,uAxis=0,uKeep=-1,uCamera=0,uTool=0,uCompare=-1,uTheme=0,uEffects=1,uStyle=0).items():oi(n,v)
for n,v in dict(uRadii=(1.,.96,1.),uPeel=(.91,.4,.07),uFlesh=(1.,.7,.23),uAccent=(1.,.9,.65),uBounds=(1.,.96,1.),uCenter=(0.,0.,0.),uBackground=(.1,.15,.2)).items():ov(n,*v)
def odyssey_pixel():
    bind(G,"glDrawArrays",None,U,I,I)(5,0,4)
    pix=(C.c_ubyte*(16*16*4))()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(0,0,16,16,0x1908,0x1401,pix)
    assert bind(G,"glGetError",U)()==0
    pixels=[tuple(pix[i:i+3]) for i in range(0,len(pix),4)]
    assert len(set(pixels))>8,"Odyssey image unexpectedly uniform"
    return pixels
whole=odyssey_pixel()
of("uPhase",.58)
cut=odyssey_pixel()
assert whole!=cut,"Odyssey cutting phase did not change image"
of("uPhase",0.)
stage_pixels=[]
for stage in range(12):
    oi("uStage",stage);stage_pixels.append(tuple(odyssey_pixel()))
assert len(set(stage_pixels))>=8,"Odyssey material regimes did not differ"
print("PASS: Odyssey raycasting, cut phase, 12 scale regimes and text shader link")
# Exact TerraRoll shaders; actual draw with normalized native instance attributes.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/TerraPainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==4
tp=compression_link(shaders[0],shaders[1]);tt=compression_link(shaders[2],shaders[3])
bind(G,"glUseProgram",None,U)(tp)
bind(G,"glBindVertexArray",None,U)(dvao)
bind(G,"glViewport",None,I,I,I,I)(0,0,16,16)
bind(G,"glUniformMatrix4fv",None,I,I,C.c_ubyte,C.POINTER(F))(loc(tp,b"uVP"),1,0,(F*16)(1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1))
bind(G,"glUniform3f",None,I,F,F,F)(loc(tp,b"uEye"),0,2,3)
bind(G,"glUniform3f",None,I,F,F,F)(loc(tp,b"uFog"),.5,.7,.9)
bind(G,"glUniform1i",None,I,I)(loc(tp,b"uWorld"),0)
bind(G,"glUniform1i",None,I,I)(loc(tp,b"uStyle"),0)
for i in range(1,7):bind(G,"glDisableVertexAttribArray",None,U)(i)
attr(1,0,1,0,1);attr(2,0,0,0,1);attr(3,1,1,1,1);attr(4,0,0,0,1);attr(5,.4,.6,.8,1)
bind(G,"glDisable",None,U)(0x0B71)
terra_pixels=[]
for k in range(9):
    attr(6,k,0,0,1)
    bind(G,"glClearColor",None,F,F,F,F)(0,0,0,1)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(4,0,3)
    pix=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pix)
    assert bind(G,"glGetError",U)()==0 and max(pix[:3])>10,("Terra empty render",k,list(pix))
    terra_pixels.append(tuple(pix[:3]))
assert len(set(terra_pixels))>=3,terra_pixels
print("PASS: TerraRoll instanced native mesh materials and text shader link",terra_pixels)
bind(G,"glUniform1i",None,I,I)(loc(tp,b"uPremium"),2)
pbr_pixels=[]
for k in range(10):
    attr(6,k,0,0,1)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(4,0,3)
    pix=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pix)
    assert bind(G,"glGetError",U)()==0 and max(pix[:3])>10,("Terra PBR empty",k,list(pix))
    pbr_pixels.append(tuple(pix[:3]))
assert len(set(pbr_pixels))>=3 and pbr_pixels[:9]!=terra_pixels,pbr_pixels
print("PASS: Terra GGX metallic/roughness materials",pbr_pixels)
# Native SliceForge mesh and interior shaders.
source=pathlib.Path("app/src/main/kotlin/com/techwadh/store/SlicePainter.kt").read_text()
shaders=re.findall(r'"""\s*(#version 300 es.*?)"""\.trimIndent\(\)',source,re.S)
assert len(shaders)==4
sp=compression_link(shaders[0],shaders[1]);st=compression_link(shaders[2],shaders[3])
bind(G,"glUseProgram",None,U)(sp)
bind(G,"glBindVertexArray",None,U)(dvao)
bind(G,"glUniformMatrix4fv",None,I,I,C.c_ubyte,C.POINTER(F))(loc(sp,b"uVP"),1,0,(F*16)(1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1))
for n,v in dict(uPos=(0.,0.,0.),uScale=(1.,1.,1.),uPeel=(.1,.5,.2),uFlesh=(.9,.3,.4),uAccent=(1.,.9,.6),uEye=(0.,2.,3.)).items():
    bind(G,"glUniform3f",None,I,F,F,F)(loc(sp,n.encode()),*v)
attr(1,0,0,1,1);attr(2,1,0,0,1)
slice_pixels=[]
for k in range(122):
    bind(G,"glUniform1i",None,I,I)(loc(sp,b"uMaterial"),k)
    bind(G,"glClear",None,U)(0x4000)
    bind(G,"glDrawArrays",None,U,I,I)(4,0,3)
    pix=(C.c_ubyte*4)()
    bind(G,"glReadPixels",None,I,I,I,I,U,U,P)(8,8,1,1,0x1908,0x1401,pix)
    assert bind(G,"glGetError",U)()==0 and max(pix[:3])>10,("SliceForge empty",k,list(pix))
    slice_pixels.append(tuple(pix[:3]))
assert len(set(slice_pixels))>=4,slice_pixels
print("PASS: SliceForge native materials and text shader link",slice_pixels)
bind(E,"eglMakeCurrent",U,P,P,P,P)(display,None,None,None)
bind(E,"eglDestroyContext",U,P,P)(display,ctx)
bind(E,"eglDestroySurface",U,P,P)(display,surface)
bind(E,"eglTerminate",U,P)(display)
