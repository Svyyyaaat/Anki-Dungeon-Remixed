/* All shaders of the sketch. The floor is lit in "texel space": every 1/16-tile square of the
   level has a place in a few textures as big as the map (one for floors and wall tops, one for
   each wall side), and light is worked out there, once per square. So light and shadow always
   come in whole pixels, whatever the camera does. */
const WALL = 1.12;   // height of a wall, in tiles
const DEEP = 0.15;   // how far water lies below the floor

const HEAD = `#version 300 es
precision highp float; precision highp int; precision highp sampler2D; precision highp sampler2DArray;
const float WH=${WALL.toFixed(3)}, DEEP=${DEEP.toFixed(3)}, KY=${(1 / WALL).toFixed(4)};
`;

/* Two cameras in one. The tilted one looks at the scene in perspective. The exact one draws every
   tile as the same square, right where the game's own map would draw it: s is a place on that map.
   uFlat goes from 0 (tilted) to 1 (exact), and in between everything glides from one to the other. */
const CAMERA = `
uniform mat4 uVP; uniform vec4 uMap; uniform float uFlat,uDist;
vec4 both(vec3 P,vec2 s,float d){ return mix(uVP*vec4(P,1),vec4(s*uMap.xy+uMap.zw,d*2.-1.,1.)*uDist,uFlat); }
float order(float z){ return .6-.4*clamp(z/80.,0.,1.); }
`;

const NOISE = `
float hash(vec2 p){ vec3 q=fract(vec3(p.xyx)*.1031); q+=dot(q,q.yzx+33.33); return fract((q.x+q.y)*q.z); }
float noise(vec2 p){ vec2 i=floor(p),f=fract(p); f=f*f*(3.-2.*f);
  return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y); }
`;

/* where a square of the light textures is in the world */
const TEXEL = `
uniform sampler2D uH; uniform ivec2 uSize; uniform int uLayer;
float hAt(vec2 p){ ivec2 q=ivec2(floor(p*16.));
  if(any(lessThan(q,ivec2(0)))||any(greaterThanEqual(q,uSize))) return WH;
  return texelFetch(uH,q,0).r*4.-2.; }
bool wallAt(ivec2 f){ return texelFetch(uH,f,0).g>.5; }
void place(ivec2 f, out vec3 P, out vec3 N, out vec3 T, out vec3 B, out bool wall){
  wall=wallAt(f); vec4 h=texelFetch(uH,f,0);
  ivec2 c=f/16; vec2 l=(vec2(f%16)+.5)/16.;
  bool door=h.a>.5; float y=wall||door?(1.-l.y)*WH:-l.y*WH, in_=door?-.28:0., is=door?-.34:0.;
  if(uLayer==0){ P=vec3((float(f.x)+.5)/16.,wall?WH:(h.b>.5?-DEEP:0.),(float(f.y)+.5)/16.); N=vec3(0,1,0);T=vec3(1,0,0);B=vec3(0,0,1); }
  else if(uLayer==1){ P=vec3(float(c.x)+l.x,y,float(c.y)+1.03+in_); N=vec3(0,0,1);T=vec3(1,0,0);B=vec3(0,-1,0); }
  else if(uLayer==2){ P=vec3(float(c.x)+1.03+is,y,float(c.y)+l.x); N=vec3(1,0,0);T=vec3(0,0,1);B=vec3(0,-1,0); }
  else { P=vec3(float(c.x)-.03-is,y,float(c.y)+l.x); N=vec3(-1,0,0);T=vec3(0,0,1);B=vec3(0,-1,0); }
}
`;

const SH = {};

SH.full = `#version 300 es
void main(){ vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2); gl_Position=vec4(p*2.-1.,0,1); }`;

/* one lamp, or one ceiling grate, added to the light textures */
SH.bake = HEAD + TEXEL + `
uniform sampler2DArray uAlb;
uniform vec3 uLp,uLc; uniform float uLr; uniform bool uGrate; uniform vec4 uRect; uniform vec3 uUp; uniform vec3 uCh; uniform int uSamples; uniform float uBump;
layout(location=0) out vec4 o0; layout(location=1) out vec4 o1; layout(location=2) out vec4 o2;
float lu(ivec2 f){ f=clamp(f,ivec2(0),uSize-1); vec4 a=texelFetch(uAlb,ivec3(f,uLayer),0); return dot(a.rgb,vec3(.35,.5,.15)); }
float clear(vec3 P,vec3 D,float len){            // 1 if nothing is in the way
  float st=1.25/16., n=min(len/st,110.);
  for(float i=1.;i<n;i++){ vec3 q=P+D*(i*st); if(q.y>WH) return 1.; if(hAt(q.xz)>q.y+.01) return 0.; }
  return 1.; }
void main(){
  ivec2 f=ivec2(gl_FragCoord.xy); vec3 P,N,T,B; bool wall; place(f,P,N,T,B,wall);
  bool top=uLayer==0&&wall;
  vec2 g=vec2(lu(f-ivec2(1,0))-lu(f+ivec2(1,0)),lu(f-ivec2(0,1))-lu(f+ivec2(0,1)));
  vec3 Nb=normalize(N+(T*g.x+B*g.y)*uBump);
  float v=0.;
  if(uGrate){
    vec2 q=P.xz+uUp.xz/uUp.y*(uLp.y-P.y)-uRect.xy;
    if(all(lessThan(abs(q),uRect.zw))){
      vec2 b=fract(q*2.+.5); float bar=step(.2,b.x)*step(.2,b.y);
      if(bar>0.) v=max(dot(Nb,uUp),0.)*clear(P+N*.02,uUp,6.);
    } else { // a little spill around it
      float e=length(max(abs(q)-uRect.zw,0.)); v=.07*exp(-e*2.2)*max(dot(Nb,uUp),0.);
    }
  } else {
    vec3 L=uLp; if(top) L.y=max(L.y,WH+.35);
    vec3 d=L-P; float r=length(d); if(r<uLr){
      float a=1.-(r*r)/(uLr*uLr); a=a*a/(1.+r*r*.55);
      vec3 D=d/r; float nl=top?max(dot(Nb,D),0.)*.55:max((dot(Nb,D)+.22)/1.22,0.);
      if(dot(N,D)<-.02) nl=0.;
      float s=0.;
      if(top) s=1.; else for(int i=0;i<uSamples;i++){ vec3 j=uSamples==1?vec3(0):vec3(i%2==0?-.11:.11,(i/2)%2==0?-.03:.07,.02); vec3 e=L+j-P; float m=length(e); s+=clear(P+N*.02,e/m,m-.12); }
      if(!top) s/=float(uSamples);
      v=a*nl*s;
    }
  }
  vec3 c=uLc*v; o0=vec4(c*uCh.x,0); o1=vec4(c*uCh.y,0); o2=vec4(c*uCh.z,0);
}`;

/* cold light + soft light from everywhere + what bounces off lit places, darker in corners */
SH.gather = HEAD + TEXEL + NOISE + `
uniform sampler2DArray uCold,uWA,uWB; uniform vec3 uSky,uBounce; out vec4 o;
void main(){
  ivec2 f=ivec2(gl_FragCoord.xy); vec3 P,N,T,B; bool wall; place(f,P,N,T,B,wall);
  float open=0.,tot=0.;
  for(int i=0;i<28;i++){ float a=float(i)*2.399+.3, r=sqrt((float(i)+.5)/28.);
    vec3 d=N*sqrt(1.-r*r*.9)+(T*cos(a)+B*sin(a))*r; float k=.12+.62*fract(float(i)*.618);
    vec3 q=P+N*.03+d*k; float w=1.2-k; tot+=w; if(hAt(q.xz)<q.y && !(q.y<0.&&hAt(q.xz)>-.3)) open+=w; }
  float ao=open/tot; ao=mix(.12,1.,ao*ao);
  vec2 uv=(vec2(f)+.5)/vec2(uSize); vec2 bo=uLayer==1?vec2(0,.9):uLayer==2?vec2(.9,0):uLayer==3?vec2(-.9,0):vec2(0);
  vec2 bu=uv+bo*16./vec2(uSize);
  vec3 b=textureLod(uWA,vec3(bu,0),5.).rgb+textureLod(uWB,vec3(bu,0),5.).rgb+textureLod(uCold,vec3(bu,0),5.).rgb
    +.5*(textureLod(uWA,vec3(bu,0),4.).rgb+textureLod(uWB,vec3(bu,0),4.).rgb);
  if(uLayer==0&&wall) b*=.35;
  float up=uLayer==0?1.:uLayer==1?.72:.6;
  o=vec4(texelFetch(uCold,ivec3(f,uLayer),0).rgb+(uSky*up+b*uBounce)*ao,ao);
}`;

/* the lamp that goes with the hero: worked out again every frame, only around them */
SH.lamp = HEAD + TEXEL + `
uniform vec3 uLp; uniform float uLr; out vec4 o;
void main(){ ivec2 f=ivec2(gl_FragCoord.xy); vec3 P,N,T,B; bool wall; place(f,P,N,T,B,wall);
  if(uLayer==0&&wall){ o=vec4(0); return; }
  vec3 d=uLp-P; float r=length(d); if(r>uLr){ o=vec4(0); return; }
  vec3 D=d/r; float a=1.-r/uLr; a=a*a*(3.-2.*a); float v=a*max((dot(N,D)+.35)/1.35,0.);
  if(dot(N,D)<-.02) v=0.;
  float st=1.5/16., n=min(r/st-2.,60.); vec3 S=P+N*.02;
  if(v>0.) for(float i=1.;i<n;i++){ vec3 q=S+D*(i*st); if(q.y>WH) break; if(hAt(q.xz)>q.y+.01){ v=0.; break; } }
  o=vec4(v); }`;

/* shadows of whoever moves: from each square, is their outline between it and the lamp? */
SH.shadow = HEAD + TEXEL + `
uniform sampler2D uAtlas; uniform vec3 uBase,uLp; uniform bool uSun; uniform vec4 uFrame; uniform float uFlip,uShare; uniform vec4 uCh; out vec4 o;
void main(){ ivec2 f=ivec2(gl_FragCoord.xy); vec3 P,N,T,B; bool wall; place(f,P,N,T,B,wall);
  if(uLayer==0&&wall) discard;
  vec2 e=(P.xz-uBase.xz)*vec2(1.,1.5); float r=length(e); float blob=uLayer==0&&P.y>-.01?step(r,.36)*.55:0.;
  vec3 L=uSun?P+uLp*9.:uLp; vec3 D=L-P; vec2 n=normalize(uSun?uLp.xz:uLp.xz-uBase.xz);
  float den=dot(D.xz,n), t=dot(uBase.xz-P.xz,n)/den; float s=0.;
  if(t>-.02&&t<1.){ vec3 h=P+D*t; vec2 q=h.xz-uBase.xz; float u=dot(q,vec2(n.y,-n.x)); if(n.y<0.) u=-u;
    vec2 a=vec2((u*uFlip)*16.+uFrame.z*.5,uFrame.w-(h.y-uBase.y)*16.);
    if(all(greaterThan(a,vec2(0)))&&all(lessThan(a,uFrame.zw))) s=step(.5,texelFetch(uAtlas,ivec2(uFrame.xy+a),0).a);
    s*=1.-smoothstep(1.1,3.,distance(P,uBase)); }
  float v=max(s*uShare,0.); vec4 c=uCh*v; c.a=max(c.a,blob); if(max(v,blob)<=0.) discard; o=c; }`;

/* the light at one place, shared by everything that is drawn into the scene */
const LIGHT = `
uniform sampler2DArray uCold,uWA,uWB,uLamp,uMask; uniform sampler2D uFow; uniform vec2 uFl; uniform vec3 uLampC; uniform vec2 uTex; uniform vec3 uHaze; uniform vec4 uCam; uniform float uFlat; uniform vec3 uFill;
vec3 lightAt(vec3 uvw){
  vec3 c=texture(uCold,uvw).rgb,a=texture(uWA,uvw).rgb,b=texture(uWB,uvw).rgb; vec4 m=texture(uMask,uvw);
  float warm=max(m.r,m.g);
  vec3 L=c*(1.-m.b*.9)*(1.-warm*.3)+a*uFl.x*(1.-m.r)+b*uFl.y*(1.-m.g);
  L=(L+uLampC*texture(uLamp,uvw).r*(1.-max(warm,m.b)*.5)+uFill)*(1.-m.a);
  float l=max(max(L.r,L.g),L.b)+1e-4, s=sqrt(l)*9., q=(floor(s)+smoothstep(.35,.65,fract(s)))/9.; return L*mix(1.,q*q/l,.75); }
vec3 fogOf(vec3 c,vec2 xz){ vec2 f=texture(uFow,xz*16./uTex).rg; float seen=smoothstep(.05,.95,f.r), known=smoothstep(.1,.9,f.g);
  vec3 dim=mix(vec3(dot(c,vec3(.3,.5,.2))),c,.72)*vec3(.50,.54,.68); return mix(mix(uHaze*.32,dim,known),c,seen); }
vec3 haze(vec3 c,vec3 P){ float d=distance(P,uCam.xyz)-uCam.w; float h=(1.-exp(-max(d,0.)*.045))*(1.-uFlat); h=max(h,clamp(-P.y-.3,0.,1.)*.9); return mix(c,uHaze,h*.8); }
`;

SH.worldV = HEAD + CAMERA + `
layout(location=0) in vec3 aP; layout(location=1) in vec3 aU; layout(location=2) in vec2 aK; layout(location=3) in vec4 aS;
out vec3 vP; out vec3 vU; flat out float vK; out float vD;
void main(){ vP=aP; vU=vec3(aU.x,mix(aU.y,aS.w,uFlat),aU.z); vK=aK.x; vD=aK.y; gl_Position=both(aP,aS.xy,aS.z); }`;

SH.worldF = HEAD + NOISE + LIGHT + `
uniform sampler2DArray uAlb; uniform sampler2D uH,uWater; uniform float uT; uniform vec3 uWaterC,uCeil; uniform vec4 uMark;
in vec3 vP; in vec3 vU; flat in float vK; in float vD; out vec4 o;
vec2 crisp(vec2 t){ vec2 d=max(fwidth(t),1e-4),f=fract(t); return floor(t)+clamp(f/d,0.,.5)+clamp((f-1.)/d+.5,0.,.5); }
float hAt(vec2 p){ return texelFetch(uH,ivec2(floor(p*16.)),0).r*4.-2.; }
void main(){
  vec2 t=vU.xy; vec3 V=normalize(mix(normalize(vP-uCam.xyz),normalize(vec3(0,-1,-KY)),uFlat)); vec3 c;
  if(vK<.5){                                   // floors, tops and sides
    vec3 uvw=vec3(crisp(t)/uTex,vU.z); vec4 a=texture(uAlb,uvw); if(a.a<.4) discard;
    c=a.rgb*lightAt(uvw);
  } else if(vK<1.5){                           // water, with the edge of the floor standing over it
    ivec2 e=ivec2(floor(t)); vec4 a=texelFetch(uAlb,ivec3(e,0),0);
    if(a.a>.5){ vec3 uvw=vec3(crisp(t)/uTex,0); a=texture(uAlb,uvw); c=a.rgb/max(a.a,.5)*lightAt(vec3((floor(t)+.5)/uTex,0)); }
    else {
      vec2 dl=V.xz/-V.y*DEEP*16.; bool side=false; vec2 q=t;
      for(int i=1;i<=3;i++){ q=t+dl*(float(i)/3.); vec4 g=texelFetch(uAlb,ivec3(floor(q),0),0); if(g.a>.5||texelFetch(uH,ivec2(floor(q)),0).g>.5){ side=true; a=g; break; } }
      vec2 s=floor(q)+.5;
      if(side){ c=a.rgb*lightAt(vec3((s+vec2(0,1))/uTex,0))*.42; }
      else {
        float tt=floor(uT*5.)/5.;
        float r1=noise(s*vec2(.11,.3)+vec2(tt*.35,-tt*.5)), r2=noise(s*vec2(.23,.5)-vec2(tt*.6,tt*.3)+7.);
        float rip=r1*.6+r2*.4;
        vec3 L=lightAt(vec3(s/uTex,0));
        vec3 w=texture(uWater,floor(s+vec2(tt*3.,tt*2.)+floor((r1-.5)*4.))/32.+1./64.).rgb;
        c=w*uWaterC*(L*.75+.02);
        // what stands behind it shows in it
        vec3 R=normalize(vec3(V.x+(r2-.5)*.18,-V.y,V.z)); vec3 Q=vec3(s.x/16.,0.,s.y/16.); vec3 rc=uCeil; float st=1.5/16./length(R.xz);
        for(int i=1;i<16;i++){ vec3 z=Q+R*(float(i)*st); if(z.y>WH) break; float h=hAt(z.xz);
          if(h>z.y){ ivec2 cc=ivec2(floor(z.xz)); if(texelFetch(uH,ivec2(floor(z.xz*16.)),0).g>.5){
              vec2 uv=vec2(floor(z.x*16.)+.5,float(cc.y)*16.+floor((1.-z.y/WH)*16.)+.5)/uTex; rc=texture(uAlb,vec3(uv,1)).rgb*lightAt(vec3(uv,1)); }
            break; } }
        c+=rc*(.42+.3*(rip-.5));
        float sp=step(.735,rip)*step(.45,hash(s+floor(tt*2.))); c+=L*sp*.5+rc*sp*.3;
        c*=.9+.25*rip;
      }
    }
  } else if(vK<2.5){                           // the side of a chasm
    vec3 uvw=vec3(crisp(t)/uTex,vU.z); c=texture(uAlb,uvw).rgb*lightAt(uvw); c=mix(c,uHaze*.9,smoothstep(-.1,-1.05,vP.y));
  } else {                                     // mist deep down
    vec2 s=floor(vP.xz*16.)/16.; float n=noise(s*.7+vec2(uT*.06,uT*.03))*.6+noise(s*1.9-vec2(uT*.05,0))*.4;
    n=floor(n*7.)/7.; c=uHaze*(.55+1.6*n*n);
  }
  if(vK<1.5&&vU.z<.5&&uMark.w!=0.){             // the tile that was picked: corners, one pixel wide
    vec2 k=floor(t)-uMark.xy*16.; if(all(greaterThanEqual(k,vec2(0)))&&all(lessThan(k,vec2(16)))){ vec2 e=min(k,15.-k);
      if(min(e.x,e.y)<1.&&max(e.x,e.y)<4.) c=mix(c,uMark.z<.5?vec3(1.,.95,.6):vec3(1.3,.25,.15),abs(uMark.w)); } }
  c*=vD; if(vK<2.5) c=haze(c,vP);
  c=fogOf(c,vK<.5&&vU.z<.5&&vP.y>.1?vP.xz:vP.xz);
  o=vec4(c,1);
}`;

/* upright pixel sprites: they stand straight up, drawn a bit taller so their pixels stay square */
SH.spriteV = HEAD + CAMERA + `
layout(location=0) in vec3 aP; layout(location=1) in vec4 aU; layout(location=2) in vec4 aB; layout(location=3) in vec3 aD1; layout(location=4) in vec3 aC1; layout(location=5) in vec3 aD2; layout(location=6) in vec3 aC2;
uniform float uStretch,uT; uniform bool uMirror; uniform sampler2DArray uCold,uWA,uWB,uLamp; uniform vec2 uTex,uFl; uniform vec3 uLampC;
out vec3 vP; out vec4 vU; flat out vec4 vB; flat out vec3 vD1,vC1,vD2,vC2,vA,vW; out vec2 vS;
void main(){ vec3 p=aP; float ly=aU.z; float y=p.y+ly*uStretch; if(uMirror) y=-2.*DEEP-y*.92;
  float up=p.y*KY+ly; vS=vec2(p.x,uMirror?p.z+(2.*DEEP*KY+up*.92):p.z-up);
  vP=vec3(p.x,y,p.z); vU=vec4(aU.xy,ly,aU.w); vB=aB; vD1=aD1; vC1=aC1; vD2=aD2; vC2=aC2;
  vec3 g=vec3(aB.xy*16./uTex,0);
  vA=textureLod(uCold,g,3.).rgb; vW=textureLod(uWA,g,3.).rgb*uFl.x+textureLod(uWB,g,3.).rgb*uFl.y+uLampC*textureLod(uLamp,g,0.).r*1.5;
  gl_Position=both(vP,vS,order(p.z)); }`;

SH.spriteF = HEAD + NOISE + CAMERA + LIGHT.replace('uniform float uFlat; ', '') + `
uniform sampler2D uAtlas,uNorm,uH; uniform float uT; uniform bool uMirror,uGhost;
in vec3 vP; in vec4 vU; flat in vec4 vB; flat in vec3 vD1,vC1,vD2,vC2,vA,vW; in vec2 vS; out vec4 o;
float band(float x){ return x<.12?0.:x<.45?.38:x<.75?.72:1.; }
void main(){
  vec2 t=vU.xy;
  if(vU.w>0.){ float k=floor(vU.z*16.)/16.; float w=noise(vec2(uT*.55+vB.x*.35,vB.y*.4))*2.-1.; t.x-=floor(w*k*vU.w*3.2+.5); }
  ivec2 q=ivec2(floor(t)); 
  if(vU.w>0.&&floor(t.x/16.)!=floor(vU.x/16.)) discard;
  vec4 a=texelFetch(uAtlas,q,0); if(a.a<.5) discard;
  vec4 n=texelFetch(uNorm,q,0); vec2 e=n.xy*2.-1.; e.y=-e.y; float edge=n.z;
  vec3 N=normalize(vec3(e*1.25,.75)); vec3 c;
  if(vB.w<.5){                                 // someone or something with a shape
    vec3 L=vA*.95+vW*.38;
    L+=vC1*band(dot(N,vD1))+vC2*band(dot(N,vD2));
    vec3 rim=(vC1*smoothstep(.25,.6,dot(e,normalize(vD1.xy+1e-4)))+vC2*smoothstep(.25,.6,dot(e,normalize(vD2.xy+1e-4))))*step(.35,edge);
    L=mix(vec3(dot(L,vec3(.35,.5,.15))),L,.62);  // enough colour to belong here, not so much that white hair turns orange
    c=a.rgb*L+rim*(a.rgb*.85+.1); float m=max(max(c.r,c.g),c.b); c/=1.+m*.42;
  } else {                                     // grass: takes the light of the ground it stands on
    vec3 uvw=vec3(vec2(vP.x,vB.y)*16./uTex,0); uvw.xy=(floor(uvw.xy*uTex)+.5)/uTex;
    vec3 L=textureLod(uCold,uvw,1.5).rgb+textureLod(uWA,uvw,1.5).rgb*uFl.x+textureLod(uWB,uvw,1.5).rgb*uFl.y+uLampC*textureLod(uLamp,uvw,0.).r;
    c=a.rgb*L*(.6+2.5*vU.z*vU.z+.5*vU.z);
  }
  c=mix(c,vec3(1.9,.35,.25),vB.z);
  if(uGhost){ o=vec4(fogOf(a.rgb*vec3(.55,.7,1.)*.5,vB.xy),.5); return; }
  if(uMirror){ // only where the line of sight meets water
    vec3 V=vP-uCam.xyz; float k=(-DEEP-uCam.y)/V.y; vec3 W=mix(uCam.xyz+V*k,vec3(vS.x,-DEEP,vS.y-DEEP*KY),uFlat); ivec2 wq=ivec2(floor(W.xz*16.));
    if(texelFetch(uH,wq,0).b<.5) discard; float wob=noise(vec2(floor(W.z*16.)*.8,uT*1.6)); if(wob>.8) discard;
    vec4 cp=both(W,vS,.8); gl_FragDepth=cp.z/cp.w*.5+.5-.0004; c=haze(c,W); o=vec4(fogOf(c,W.xz)*.42,.6); return; }
  gl_FragDepth=gl_FragCoord.z;
  c=haze(c,vec3(vP.x,0,vP.z)); o=vec4(fogOf(c,vB.xy),1);
}`;

/* flames, beams, sparks and mist: things that shine */
SH.glowV = HEAD + CAMERA + `
layout(location=0) in vec3 aP; layout(location=1) in vec4 aU; layout(location=2) in vec4 aB; uniform float uStretch; uniform bool uMirror;
out vec3 vP; out vec4 vU; flat out vec4 vB; out vec2 vS;
void main(){ vec3 p=aP; bool beam=aU.z>.5&&aU.z<1.5; float up=p.y*KY+aU.w*(beam?uStretch*KY:1.); vS=vec2(p.x,uMirror?p.z+(2.*DEEP*KY+up*.92):p.z-up);
  p.y+=aU.w*uStretch; if(uMirror) p.y=-2.*DEEP-p.y*.92; vP=p; vU=aU; vB=aB; gl_Position=both(p,vS,order(aB.y+.02)); }`;

SH.glowF = HEAD + NOISE + CAMERA + `
uniform sampler2D uFow,uH; uniform vec2 uTex,uFl; uniform float uT; uniform bool uMirror; uniform vec4 uCam; uniform vec3 uF0,uF1,uF2,uF3,uBeam;
in vec3 vP; in vec4 vU; flat in vec4 vB; in vec2 vS; out vec4 o;
void main(){
  float kind=vU.z, seed=vB.z; vec3 c=vec3(0); float a=1.;
  if(kind<.5){                                 // flame, 10x11 squares
    vec2 p=floor(vU.xy)+.5; float t=floor(uT*10.)/10.+seed*13.; float y=p.y/11.,x=(p.x-5.)/5.;
    x+=(noise(vec2(y*2.6-t*1.9,seed*9.))-.5)*y*1.25;
    float w=mix(.8,.12,y)*smoothstep(-.14,.2,y);
    float v=1.-abs(x)/w-y*.42+(noise(vec2(p.x*.5+seed*31.,p.y*.34-t*4.6))-.5)*.95;
    if(v<.04) discard; c=v>.86?uF0:v>.52?uF1:v>.24?uF2:uF3;
  } else if(kind<1.5){                         // a beam of light from a grate
    float x=vU.x,y=vU.y; float e=smoothstep(0.,.1,x)*smoothstep(1.,.9,x); float s=noise(vec2(floor(x*22.)+seed*50.,uT*.08));
    a=e*(.35+.9*s*s)*smoothstep(0.,.07,y)*smoothstep(1.,.25,y); c=uBeam*a*vB.w; 
  } else {                                     // a spark or a bit of dust
    a=vB.w; c=(kind<2.5?uF1*.7:uBeam*2.2)*a;
  }
  vec2 xz=vB.xy; if(uMirror){ if(kind>.5) discard; vec3 V=vP-uCam.xyz; float k=(-DEEP-uCam.y)/V.y; vec3 W=mix(uCam.xyz+V*k,vec3(vS.x,-DEEP,vS.y-DEEP*KY),uFlat);
    if(texelFetch(uH,ivec2(floor(W.xz*16.)),0).b<.5) discard; vec4 cp=both(W,vS,.8); gl_FragDepth=cp.z/cp.w*.5+.5-.0004; xz=W.xz; c*=.35; }
  else gl_FragDepth=gl_FragCoord.z;
  vec2 f=texture(uFow,xz*16./uTex).rg; float k=mix(.5*f.g,1.,f.r); if(k<.02) discard; o=vec4(c*k,a*max(f.g,f.r));
}`;

/* picture passes */
SH.down = HEAD + `uniform sampler2D uS; uniform vec2 uPx; uniform float uCut; out vec4 o;
vec3 g(vec2 p){ return min(texture(uS,p).rgb,vec3(6.)); }
void main(){ vec2 p=gl_FragCoord.xy*2.*uPx; vec3 c=g(p)*.25; for(int i=0;i<4;i++){ vec2 d=vec2(i%2==0?-1.:1.,i<2?-1.:1.); c+=g(p+d*uPx*1.0)*.1875; }
  if(uCut>0.){ float l=max(max(c.r,c.g),c.b); c*=smoothstep(uCut,uCut*2.2,l); } o=vec4(c,1); }`;
SH.up = HEAD + `uniform sampler2D uS; uniform vec2 uPx; uniform float uK; out vec4 o;
void main(){ vec2 p=gl_FragCoord.xy*.5*uPx; vec3 c=texture(uS,p).rgb*.25; for(int i=0;i<4;i++){ vec2 d=vec2(i%2==0?-1.:1.,i<2?-1.:1.); c+=texture(uS,p+d*uPx).rgb*.1875; } o=vec4(c*uK,1); }`;
SH.final = HEAD + NOISE + `uniform sampler2D uS,uBloom,uSoft1,uSoft2; uniform vec2 uRes; uniform vec4 uTilt; uniform float uBloomK,uExp,uDark,uBlur; uniform vec3 uShade,uLightC; out vec4 o;
void main(){ vec2 p=gl_FragCoord.xy/uRes; vec3 c=texture(uS,p).rgb;
  float b=p.y>uTilt.x?(p.y-uTilt.x)/uTilt.y:(uTilt.z-p.y)/uTilt.w; b=clamp(b,0.,1.)*uBlur;
  c=mix(c,texture(uSoft1,p).rgb,smoothstep(.0,.45,b)); c=mix(c,texture(uSoft2,p).rgb,smoothstep(.45,1.,b));
  c+=texture(uBloom,p).rgb*uBloomK; c*=uExp;
  c=c*(1.+c*.12)/(1.+c*.62); 
  float l=dot(c,vec3(.3,.55,.15)); c=mix(vec3(l),c,1.16); c*=mix(uShade,uLightC,smoothstep(.0,.55,l));
  vec2 v=(p-.5)*vec2(1.,1.12); c*=1.-dot(v,v)*(.3+.65*uBlur); c*=uDark;
  c=pow(max(c,0.),vec3(.88)); c+=(hash(gl_FragCoord.xy)-.5)/255.; o=vec4(c,1); }`;
