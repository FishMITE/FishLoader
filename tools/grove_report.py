"""Build an offline, frame-aligned comparison of three -PprofileGroveFrames runs."""
import argparse
import base64
import json
from pathlib import Path
import re
import zlib


def recording(folder, region):
    profile = (folder / "profile.txt").read_text()
    size = re.search(rf"Grove frames {region} (\d+)x(\d+) count 64", profile)
    if not size:
        raise ValueError(f"Missing {region} dimensions in {folder}")
    w, h = map(int, size.groups())
    data = (folder / f"grove-{region}.bin").read_bytes()
    if len(data) != 64 * w * h:
        raise ValueError(f"Incomplete recording in {folder}")
    return w, h, base64.b64encode(zlib.compress(data, 3)).decode("ascii")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("reference", type=Path)
    parser.add_argument("before", type=Path)
    parser.add_argument("after", type=Path)
    parser.add_argument("-o", "--output", type=Path, required=True)
    args = parser.parse_args()
    runs = [args.reference, args.before, args.after]
    regions = {}
    for region in ("canopy", "grass"):
        recordings = [recording(folder, region) for folder in runs]
        if len({(w, h) for w, h, _ in recordings}) != 1:
            raise ValueError(f"Different {region} dimensions")
        regions[region] = recordings
    names = json.dumps([folder.name for folder in runs]).replace("<", r"\u003c")
    args.output.write_text(PAGE.replace("RUN_NAMES", names).replace("RECORDINGS", json.dumps(regions)), encoding="utf8")


PAGE = """<!doctype html>
<html lang="zh-CN"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>FishLoader · 林地逐帧对照</title>
<style>
body{margin:3vw auto;width:94%;max-width:1480px;background:#12191c;color:#e3efed;font:15px/1.6 system-ui}
h1{font-size:26px}button,select{background:#213337;color:inherit;border:1px solid #456362;border-radius:5px;padding:8px;font:inherit}
button,select,input{cursor:pointer}#frames{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:12px}
canvas{width:100%;background:black;image-rendering:pixelated}nav{display:flex;flex-wrap:wrap;align-items:center;gap:10px;margin:14px 0}
input[type=range]{flex:1;min-width:180px;accent-color:#86ddcf}strong,output{color:#8be3d4}
small,details{color:#acc3c6}details{overflow-wrap:anywhere}td,th{text-align:right;padding:6px 12px;border-bottom:1px solid #365153}
table{border-collapse:collapse;font-variant-numeric:tabular-nums}section{overflow:auto}
@media(max-width:800px){#frames{grid-template-columns:1fr}}
</style>
<h1>FishLoader · 林地逐帧对照</h1>
<nav><select id="region"><option value="canopy">树冠</option><option value="grass">草丛</option></select>
<select id="stage"><option>静止</option><option selected>慢转</option><option>停稳</option><option>快速转回</option><option>逐刻风动</option></select>
<label><input type="checkbox" id="diff">突出亮度误差 × 5</label></nav>
<div id="frames"><div>原生参考<canvas></canvas></div><div>改动前<canvas></canvas></div><div>改动后<canvas></canvas></div></div>
<nav><button id="prev">上一帧</button><input id="frame" type="range" min="0" max="63" value="16" aria-label="帧序号">
<button id="next">下一帧</button><output id="label">正在解压</output></nav>
<p>每帧只保留亮度，范围 0 到 255。误差图越亮，表示与参考差异越大。比较前先扣除每帧区域平均亮度偏移，减小自动曝光影响。快速转向期间跳过 8 帧，转回第一帧单独起算。</p>
<section><table><thead><tr><th>阶段</th><th>改动前平均绝对差</th><th>改动后平均绝对差</th><th>改动前差值 ≥ 20</th><th>改动后差值 ≥ 20</th></tr></thead><tbody></tbody></table></section>
<details><summary>参考、改动前、改动后对应的记录</summary><ol></ol></details>
<script>
const runs=RUN_NAMES, data=RECORDINGS;
const el=id=>document.getElementById(id), frame=el('frame'), stage=el('stage');
const starts=[0,16,32,40,48,64], canvases=document.querySelectorAll('canvas');
let samples, stats;
function compare(a,b,offset,n){
 let sum=0,total=0,count=0;
 for(let i=offset;i<offset+n;i++)sum+=b[i]-a[i];
 const bias=sum/n;
 for(let i=offset;i<offset+n;i++){
  const d=Math.abs(b[i]-a[i]-bias);
  total+=d;
  if(d>=20)count++;
 }
 return [total/n,100*count/n,bias];
}
function show(t){
 frame.value=t;
 t=Number(frame.value);
 const k=starts.findIndex(x=>x>t)-1;
 stage.selectedIndex=k;
 const [w,h,ref]=samples[0],n=w*h;
 el('label').textContent=stage.options[k].text+' · '+(t-starts[k]+1)+' / '+(starts[k+1]-starts[k]);
 samples.forEach(([, ,pixels],j)=>{
  const canvas=canvases[j],ctx=canvas.getContext('2d'), img=ctx.createImageData(w,h);
  for(let i=0;i<n;i++){
   const p=t*n+i, v=j&&el('diff').checked ? Math.abs(pixels[p]-ref[p]-stats[j-1][t][2])*5 : pixels[p];
   img.data.fill(v,4*i,4*i+3);
   img.data[4*i+3]=255;
  }
  ctx.putImageData(img,0,0);
 });
}
async function decode(entry){
 const [w,h,s]=entry;
 if(typeof s!=='string')return;
 const bytes=Uint8Array.from(atob(s),c=>c.charCodeAt(0));
 const stream=new Blob([bytes]).stream().pipeThrough(new DecompressionStream('deflate'));
 entry[2]=new Uint8Array(await new Response(stream).arrayBuffer());
}
function region(){
 samples=data[el('region').value];
 const [w,h,ref]=samples[0],n=w*h;
 canvases.forEach(c=>{c.width=w;c.height=h});
 stats=samples.slice(1).map(([, ,b])=>Array.from({length:64},(_,i)=>compare(ref,b,i*n,n)));
 const tbody=document.querySelector('tbody');
 tbody.replaceChildren();
 for(let k=0;k<5;k++){
  const row=tbody.insertRow();
  row.insertCell().textContent=stage.options[k].text;
  for(let m=0;m<2;m++)for(const values of stats){
   const part=values.slice(starts[k],starts[k+1]);
   row.insertCell().textContent=(part.reduce((s,v)=>s+v[m],0)/part.length).toFixed(3)+(m?'%':'');
  }
 }
 show(frame.value);
}
Promise.all(Object.values(data).flat().map(decode)).then(()=>{
 for(const name of runs){
  const li=document.createElement('li');
  li.textContent=name;
  document.querySelector('ol').append(li);
 }
 el('region').onchange=region;
 stage.onchange=()=>show(starts[stage.selectedIndex]);
 el('diff').onchange=frame.oninput=()=>show(frame.value);
 el('prev').onclick=()=>show(Number(frame.value)-1);
 el('next').onclick=()=>show(Number(frame.value)+1);
 region();
}).catch(e=>el('label').textContent='无法解压，请使用支持 DecompressionStream 的浏览器。'+e);
</script></html>"""


if __name__ == "__main__":
    main()
