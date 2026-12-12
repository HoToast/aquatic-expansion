"""Draw top-down plans from the pieces read out of a fully generated Forge world."""
import argparse
import json
import sys
from functools import lru_cache
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

TOOLS = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOLS))
from build import CATALOG, TEMPLATES
from plates import blocks

DATA = {r["id"]: r for r in json.loads(CATALOG.read_text(encoding="utf8"))["templates"]}
TURNS = ["NONE", "CLOCKWISE_90", "CLOCKWISE_180", "COUNTERCLOCKWISE_90"]
SCALES = {"SMALL": "小型", "MEDIUM": "中型", "LARGE": "大型", "EXTRA_LARGE": "超大型"}
BIOMES = {"minecraft:warm_ocean": "暖水海洋", "minecraft:lukewarm_ocean": "温水海洋",
          "minecraft:deep_lukewarm_ocean": "深温水海洋"}
COLORS = {"small": "#367364", "medium": "#33648a", "large": "#865617"}
FONT = Path("C:/Windows/Fonts")

@lru_cache(None)
def font(size, bold=False):
    return ImageFont.truetype(str(FONT / ("msyhbd.ttc" if bold else "msyh.ttc")), size)

@lru_cache(None)
def roof(key):
    columns = {}
    for (x, y, z), state in blocks(TEMPLATES/(key.split("atlantis/")[1]+".nbt")).items():
        if (x, z) not in columns or columns[x, z][0] < y:
            columns[x, z] = (y, state[0])
    return columns

def color(name):
    if name=="water": return (76,164,175)
    if "red_sandstone" in name: return (176,107,62)
    if "white_sandstone" in name: return (231,225,206) if "carved" not in name else (202,189,153)
    if "sandstone" in name: return (222,202,149)
    if "terracotta" in name:
        if "cyan" in name or "blue" in name:return (69,126,151)
        return (176,112,79) if "orange" in name else (209,169,69)
    if "prismarine" in name:return (68,115,111)
    return (139,95,68)

def rotate(x,z,n):
    for _ in range(n):x,z=-z,x
    return x,z

def draw(row, seed, dest):
    pieces=row["pieces"]; xmin=min(r["bounds"][0] for r in pieces);zmin=min(r["bounds"][2] for r in pieces)
    xmax=max(r["bounds"][3] for r in pieces);zmax=max(r["bounds"][5] for r in pieces)
    nx,nz=xmax-xmin+1,zmax-zmin+1; pix=min(10,735/max(nx,nz))
    left=38+(735-nx*pix)/2; top=112+(735-nz*pix)/2
    def world(x,z):return (left+(x-xmin)*pix,top+(z-zmin)*pix)
    canvas=Image.new("RGB",(1230,934),"#f5f1e7");d=ImageDraw.Draw(canvas)
    d.text((34,22),"亚特兰蒂斯遗址  ·  "+SCALES[row["scale"]]+"群落",font=font(34,True),fill="#183e43")
    d.text((36,76),f'种子 {seed}   /   {BIOMES[row["biome"]]}   /   起点区块 ({row["chunk"][0]}, {row["chunk"][1]})',
           font=font(17),fill="#536b6b")
    d.rectangle((32,111,777,860),fill="#b6cfd0")
    for x in range(xmin//16*16,xmax+1,16):
        px,_=world(x,zmin)
        if 33<=px<=776:d.line((px,112,px,859),fill="#a4bec0")
    for z in range(zmin//16*16,zmax+1,16):
        _,py=world(xmin,z)
        if 112<=py<=859:d.line((33,py,776,py),fill="#a4bec0")
    surface={}; labels=[];buildings=[]
    for p in pieces:
        key=p["id"];m=DATA[key];ox,oy,oz=p["origin"];turn=TURNS.index(p["rotation"])
        for (x,z),(y,name) in roof(key).items():
            dx,dz=rotate(x,z,turn);surface[ox+dx,oz+dz]=(oy+y,name)
        if m["category"]!="infrastructure":
            buildings.append((m,oy))
            bx,_,bz,X,_,Z=p["bounds"];labels.append(((bx+X+1)/2,(bz+Z+1)/2,len(buildings),m["category"]))
    for (x,z),(h,name) in surface.items():
        shade=max(.72,min(1.1,1+.047*(h-surface.get((x-1,z-1),(h,name))[0])))
        c=tuple(min(255,round(v*shade)) for v in color(name))
        p0=world(x,z);p1=world(x+1,z+1);d.rectangle((*p0,*p1),fill=c)
    for x,z,num,category in labels:
        px,py=world(x,z)
        d.ellipse((px-10,py-10,px+10,py+10),fill=COLORS[category],outline="#fff5d7",width=1)
        d.text((px,py),str(num),font=font(12,True),fill="white",anchor="mm")
    d.text((48,120),"北 ↑",font=font(16,True),fill="#234d52")
    d.text((802,119),f'已用 {row["spent"]} / {row["budget"]} 点',font=font(28,True),fill="#163f46")
    d.text((803,168),f'水平占地 {nx} × {nz} 格   ·   {len(buildings)} 座建筑',font=font(16),fill="#526668")
    d.line((802,204,1198,204),fill="#aac0b7")
    dy=min(32,550/max(1,len(buildings)))
    for i,(m,oy) in enumerate(buildings):
        y=222+dy*i
        d.text((805,y),f"{i+1:02}",font=font(15,True),fill=COLORS[m["category"]])
        d.text((844,y-1),m["name_zh"],font=font(17),fill="#263e40")
        d.text((1195,y),f'{m["cost"]} 点',font=font(15),fill="#587071",anchor="ra")
    extras=len(pieces)-len(buildings)
    d.text((805,797),f'广场及道路 {extras} 件',font=font(18,True),fill="#355856")
    d.text((805,829),'广场和道路不消耗建筑预算。',font=font(15),fill="#567170")
    d.text((36,883),"按实际生成区块保存的建筑位置绘制。网格每边 16 格，图中显示各列最上层的建筑方块。",font=font(16),fill="#526666")
    canvas.save(dest/(row["scale"].lower()+".png"))

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument("full_json",type=Path);parser.add_argument("out",type=Path)
    a=parser.parse_args();a.out.mkdir(parents=True,exist_ok=True)
    for row in json.loads(a.full_json.read_text(encoding="utf8")):draw(row,a.full_json.name.split("-")[0],a.out)
