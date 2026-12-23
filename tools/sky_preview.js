/* Draws the artificial sky without Minecraft, to judge the shaders quickly: node tools/sky_preview.js <folder>
 * Needs Playwright with Chromium. With "pictures" instead of a folder it redraws the pictures on the climate screen.
 * The colors are those of client/dome/Look.java and have to be kept the same by hand. */
const {chromium}=require('playwright');const fs=require('fs');
const path=require('path');const ASSETS=path.join(__dirname,'../src/main/resources/assets/mantahcorp/');const S=ASSETS+'shaders/core/';
const pictures=process.argv[2]==='pictures',out=pictures?ASSETS+'textures/gui':process.argv[2]||'.';
const still=(name,preset,time,yaw,pitch,weather='clear')=>({name,a:[preset,weather],b:[preset,weather],time,yaw,pitch});
const SHOTS=[still('climate_tropical','tropical',4,20,9),still('climate_rainforest','rainforest',5,60,8),still('climate_desert','desert',3,-100,7),still('climate_arctic','arctic',4,140,7),still('climate_swamp','swamp',4,60,7,'fog'),still('climate_redwood','redwood',4,20,14),still('redwood_dusk','redwood',12.1,-80,16),still('swamp_clear','swamp',6,-120,10),
 {...still('storm_front','tropical',5,20,28),b:['tropical','thunder'],change:.5},{...still('lightning','rainforest',6,0,20,'thunder'),flash:.9},still('dusk','desert',11.6,-80,12),still('night','desert',17,0,30),{...still('panels_start','arctic',6,0,25),power:.55}];
const es=f=>fs.readFileSync(S+f,'utf8').replace('#version 150','#version 300 es\nprecision highp float;precision highp int;');
(async()=>{const b=await chromium.launch({args:['--use-gl=swiftshader','--enable-unsafe-swiftshader','--ignore-gpu-blocklist']});const p=await b.newPage();
p.on('console',m=>console.log(m.text()));p.on('pageerror',e=>console.log('ERR',e.message));
await p.setContent('<canvas id=c width=960 height=540></canvas>');
fs.mkdirSync(out,{recursive:true});const shots=pictures?SHOTS.slice(0,6):SHOTS;
for(const s of shots){const u=await p.evaluate(run,{s:{...s,w:pictures?320:960},v:es('dome_sky.vsh'),f:es('dome_sky.fsh'),cv:es('dome_clouds.vsh'),cf:es('dome_clouds.fsh')});
 if(u)fs.writeFileSync(path.join(out,s.name+'.png'),Buffer.from(u.split(',')[1],'base64'));}
await b.close();})();
function run({s,v,f,cv,cf}){
const gl=document.getElementById('c').getContext('webgl2',{preserveDrawingBuffer:true,alpha:false});
const prog=(v,f)=>{const g=gl.createProgram();for(const[t,x]of[[gl.VERTEX_SHADER,v],[gl.FRAGMENT_SHADER,f]]){const h=gl.createShader(t);gl.shaderSource(h,x);gl.compileShader(h);if(!gl.getShaderParameter(h,gl.COMPILE_STATUS))console.log('COMPILE',gl.getShaderInfoLog(h));gl.attachShader(g,h);}gl.bindAttribLocation(g,0,'Position');gl.linkProgram(g);if(!gl.getProgramParameter(g,gl.LINK_STATUS))console.log('LINK',gl.getProgramInfoLog(g));return g;};
const col=h=>[(h>>16&255)/255,(h>>8&255)/255,(h&255)/255],lerp=(a,b,t)=>a.map((x,i)=>x+(b[i]-x)*t),mul=(a,k)=>a.map(x=>x*k),cl=(x,a,b)=>Math.min(b,Math.max(a,x));
const P={tropical:[0x2F86EC,0xAFDDF8,0x4E8A4C,70],rainforest:[0x4C8FBE,0xBBD8D4,0x3E6B43,95],desert:[0x3A7BD0,0xF0DCB4,0xB26A44,8],arctic:[0x5C9BDA,0xDDEDF8,0xDCE8F2,45],swamp:[0x7C9A9B,0xB9C4AE,0x3F4F33,92],redwood:[0x5C82BC,0xDCCFC6,0x33503F,60]};
const W={clear:null,rain:[0x59646F,0x8C979E,.75,0x9AA3AB,.8,.82,.3],thunder:[0x232932,0x4A535D,.92,0x565E68,.95,.95,.35],snow:[0x9FAEBC,0xD3DCE4,.8,0xDDE4EA,.7,.8,.4],blizzard:[0xAAB6C2,0xCBD5DE,.95,0xC6D0DA,.9,1,.86],sand:[0x9A6A38,0xC99A5E,.95,0xB98A52,.95,1,.86],fog:[0xA9B5AE,0xBCC5BB,.6,0xC3CCC4,.8,.75,.42]};
const look=(k,w,sun)=>{let[z,h,g,d]=P[k];z=col(z);h=col(h);g=col(g);let c=[1,1,1];d/=100;let cover=.12+.42*d,haze=.25*d*d;const q=W[w];if(q){z=lerp(z,col(q[0]),q[2]);h=lerp(h,col(q[1]),q[2]);c=lerp(c,col(q[3]),q[4]);cover=q[5];haze=q[6];}
const day=cl((sun+.12)/.34,0,1),dusk=Math.max(0,1-Math.abs(sun-.02)/.24)*(1-.75*haze)*(1-.6*Math.max(0,cover-.55)/.45);const nt=mul(z,.05);
z=lerp(lerp([.012,.02,.06].map((x,i)=>x+nt[i]),z,day),k==="redwood"?[.17,.12,.31]:[.22,.2,.45],dusk*(k==="redwood"?.85:.6));h=lerp(lerp([.05,.08,.17],h,day),k==="redwood"?[.74,.38,.34]:[.95,.46,.26],dusk*.8);c=lerp(mul(c,.1+.9*day),[.98,.6,.55],dusk*.5);g=lerp(mul(g,.12+.88*day),h,.35);return{z,h,c,g,air:[cover,haze]};};
const a=s.time*Math.PI*2/24;let sun=[Math.cos(a),Math.sin(a),.28];const l=Math.hypot(...sun);sun=sun.map(x=>x/l);
const A=look(s.a[0],s.a[1],sun[1]),B=look(s.b[0],s.b[1],sun[1]),kinds={tropical:0,rainforest:1,desert:2,arctic:3,swamp:4,redwood:5};
const R=s.r||32,H=s.h||22,cam=s.cam||[0,1.6,0],yaw=(s.yaw||0)*Math.PI/180,pit=(s.pitch||0)*Math.PI/180;
const fwd=[Math.cos(pit)*Math.sin(yaw),Math.sin(pit),Math.cos(pit)*Math.cos(yaw)],right=[-Math.cos(yaw),0,Math.sin(yaw)],up=[right[1]*fwd[2]-right[2]*fwd[1],right[2]*fwd[0]-right[0]*fwd[2],right[0]*fwd[1]-right[1]*fwd[0]];
const fo=1/Math.tan(35*Math.PI/180),n=.05,fa=400,proj=[fo*540/960,0,0,0,0,fo,0,0,0,0,(fa+n)/(n-fa),-1,0,0,2*fa*n/(n-fa),0];
const mv=(y,S)=>{const t=[-cam[0],y-cam[1],-cam[2]];const row=(d,sg)=>[sg*d[0],sg*d[1],sg*d[2],sg*(d[0]*t[0]+d[1]*t[1]+d[2]*t[2])];const r=[row(right,1),row(up,1),row(fwd,-1)];const m=[];for(let c=0;c<4;c++)for(let i=0;i<4;i++)m.push(i<3?r[i][c]*(c<3?S[c]:1):(c==3?1:0));return m;};
const use=(g,S,y,ex,M=S)=>{gl.useProgram(g);const u=(n,...x)=>{const q=gl.getUniformLocation(g,n);if(q)gl['uniform'+x.length+'f'](q,...x);};gl.uniformMatrix4fv(gl.getUniformLocation(g,'ProjMat'),false,proj);gl.uniformMatrix4fv(gl.getUniformLocation(g,'ModelViewMat'),false,mv(y,M));
u('Size',...S);u('Wall',H>=16?8:4);u('CameraSpot',...cam);u('Seconds',s.sec||40);u('Change',s.change??1);u('Power',s.power??1);u('Flash',s.flash||0);for(const[q,L]of[['A',A],['B',B]]){u('Zenith'+q,...L.z);u('Horizon'+q,...L.h);u('Clouds'+q,...L.c);u('Ground'+q,...L.g);u('Air'+q,...L.air);}u('SunDir',...sun);u('Night',cl(.25-sun[1]*2.5,0,1));u('Strike',s.strike||4);u('Scenery',kinds[s.a[0]],kinds[s.b[0]]);if(ex!=null)u('Layer',ex);};
const mesh=x=>{gl.bindBuffer(gl.ARRAY_BUFFER,gl.createBuffer());gl.bufferData(gl.ARRAY_BUFFER,new Float32Array(x),gl.STATIC_DRAW);gl.enableVertexAttribArray(0);gl.vertexAttribPointer(0,3,gl.FLOAT,false,0,0);gl.drawArrays(gl.TRIANGLES,0,x.length/3);};
gl.viewport(0,0,960,540);gl.enable(gl.DEPTH_TEST);gl.depthMask(true);gl.disable(gl.BLEND);gl.clearColor(.5,.7,1,1);gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
const V=[],pt=(i,j)=>{const a=Math.PI*2*i/96,u=Math.PI/2*Math.max(0,j)/24,o=Math.cos(u);V.push(Math.cos(a)*o,j<0?-1:Math.sin(u),Math.sin(a)*o);};
for(let i=0;i<96;i++)for(let j=-1;j<24;j++)for(const[x,y]of[[0,0],[1,0],[1,1],[0,0],[1,1],[0,1]])pt(i+x,j+y);
use(prog(v,f),[R-.6,H-(H>=16?8:4)-.6,R-.6],0,null,[1,1,1]);mesh(V);
const D=[];for(let i=0;i<96;i++){const a=Math.PI*2*i/96,b=Math.PI*2*(i+1)/96;D.push(0,0,0,Math.cos(a),0,Math.sin(a),Math.cos(b),0,Math.sin(b));}
gl.enable(gl.BLEND);gl.blendFunc(gl.SRC_ALPHA,gl.ONE_MINUS_SRC_ALPHA);gl.depthMask(false);const cp=prog(cv,cf);
if(!s.noclouds)for(let i=3;i>=0;i--){const y=H*[.6,.63,.66,.69][i],e=(R+.5)*Math.sqrt(1-y*y/(H+.5)/(H+.5))-1;use(cp,[e,1,e],y,i/3);mesh(D);}
const o=document.createElement('canvas');o.width=s.w===320?160:960;o.height=o.width*9/16;const x=o.getContext('2d');x.imageSmoothingQuality='high';x.drawImage(document.getElementById('c'),0,0,o.width,o.height);return o.toDataURL();}
