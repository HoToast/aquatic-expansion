"""Render inspection plates from the exported NBT and the game's textures (Pillow, QA only)."""
import argparse
import gzip
import io
import json
import math
import struct
import zipfile
from functools import lru_cache
from pathlib import Path
from PIL import Image, ImageDraw, ImageEnhance, ImageFilter, ImageFont, ImageOps

from build import CATALOG, TEMPLATES, HERE


def load_nbt(path):
    f=io.BytesIO(gzip.decompress(path.read_bytes()))
    def num(fmt): return struct.unpack(">"+fmt,f.read(struct.calcsize(">"+fmt)))[0]
    def string(): return f.read(num("H")).decode("utf8")
    def read(t):
        if t in (1,2,3,4,5,6):return num("bhiqfd"[t-1])
        if t==8:return string()
        if t==9:
            kind=num("B");return [read(kind) for _ in range(num("i"))]
        if t==10:
            out={}
            while (kind:=num("B")):
                key=string();out[key]=read(kind)
            return out
        raise ValueError(t)
    assert num("B")==10
    string()
    return read(10)


def blocks(path):
    nbt=load_nbt(path)
    pal=[(s["Name"].split(":")[1],tuple(sorted(s.get("Properties",{}).items()))) for s in nbt["palette"]]
    return {tuple(b["pos"]):pal[b["state"]] for b in nbt["blocks"]}


class Textures:
    def __init__(self, jar):
        self.jar=zipfile.ZipFile(jar)

    @lru_cache(None)
    def tile(self,name,face,facing):
        root=HERE.parents[1]/"src/main/resources/assets/aquatic_expansion/textures/block"
        if "white_sandstone" in name:
            base=name.removesuffix("_stairs").removesuffix("_slab").removesuffix("_wall")
            if face=="up" and base!="smooth_white_sandstone":base="white_sandstone_top"
            texture=Image.open(root/(base+".png")).convert("RGBA")
        else:
            loc="assets/minecraft/textures/block/"
            if "sandstone" in name:
                block=name.removesuffix("_stairs").removesuffix("_slab")
                family="red_sandstone" if "red_sandstone" in block else "sandstone"
                base=family+"_top" if face=="up" or block.startswith("smooth_") else block
            elif name=="barrel":
                base="barrel_top" if face==facing else ("barrel_bottom" if face=="up" else "barrel_side")
            elif name=="chest":
                with self.jar.open("assets/minecraft/textures/entity/chest/normal.png") as f:
                    sheet=Image.open(f).convert("RGBA")
                if face=="up":return sheet.crop((14,0,28,14))
                # Lid and body occupy separate UV islands on a single chest.
                texture=Image.new("RGBA",(14,14))
                texture.paste(sheet.crop((14,14,28,19)),(0,0))
                texture.paste(sheet.crop((14,33,28,42)),(0,5))
                return texture
            elif name in ("decorated_pot","flower_pot"):base="terracotta"
            elif name=="water":
                texture=Image.new("RGBA",(16,16),(53,150,165,190))
                ImageDraw.Draw(texture).line((1,4,8,4),fill=(117,199,196,170))
                return texture
            else:base=name
            with self.jar.open(loc+base+".png") as f:texture=Image.open(f).convert("RGBA").crop((0,0,16,16))
            if "glazed_terracotta" in name and face=="up":
                texture=texture.rotate(-90*["north","east","south","west"].index(facing))
        return texture


def cuboids(name,props):
    if name.endswith("_stairs"):
        base=props["half"]=="bottom";low,high=(.5,1) if base else (0,.5)
        yield (0,0 if base else .5,0,1,.5 if base else 1,1)
        x,z,X,Z={"north":(0,0,1,.5),"south":(0,.5,1,1),"west":(0,0,.5,1),"east":(.5,0,1,1)}[props["facing"]]
        yield x,low,z,X,high,Z
    elif name.endswith("_slab"):
        yield 0,.5 if props["type"]=="top" else 0,0,1,1 if props["type"]=="top" else .5,1
    elif name.endswith("_wall"):
        if props["up"]=="true":yield .25,0,.25,.75,1,.75
        for d,a in {"west":(0,0,.31,.5,.81,.69),"east":(.5,0,.31,1,.81,.69),
                    "north":(.31,0,0,.69,.81,.5),"south":(.31,0,.5,.69,.81,1)}.items():
            if props[d]!="none":yield a
    elif name=="flower_pot":yield .31,0,.31,.69,.38,.69
    elif name=="decorated_pot":
        yield .06,0,.06,.94,.77,.94
        yield .31,.77,.31,.69,.94,.69
        yield .25,.94,.25,.75,1,.75
    elif name=="chest":yield .06,0,.06,.94,.87,.94
    else:yield 0,0,0,1,1,1


def opaque(name):
    return not name.endswith(("_stairs","_slab","_wall")) and name not in ("water","flower_pot","decorated_pot","chest")


class Renderer:
    def __init__(self,textures,scale,steep):
        self.tex,self.s,self.steep=textures,scale,steep

    def project(self,x,y,z):
        a,b=.87,.50
        tilt=.76 if self.steep else .55
        return ((a*x+b*z)*self.s,(tilt*(b*x-a*z)-math.sqrt(1-tilt**2)*y)*self.s)

    @lru_cache(None)
    def sprite(self,name,props,occlusion):
        props=dict(props);k=math.ceil(self.s*2.2);im=Image.new("RGBA",(2*k,2*k))
        for x,y,z,X,Y,Z in sorted(cuboids(name,props),key=lambda b:.5*(b[0]+b[3])-.87*(b[2]+b[5])+.65*(b[1]+b[4])):
            for face,points,uv,shade in (
                    ("east",[(X,Y,Z),(X,Y,z),(X,y,Z)],(1-Z,1-Y,1-z,1-y),.80),
                    ("north",[(x,Y,z),(X,Y,z),(x,y,z)],(x,1-Y,X,1-y),.89),
                    ("up",[(x,Y,z),(X,Y,z),(x,Y,Z)],(x,z,X,Z),1.02)):
                texture=self.tex.tile(name,face,props.get("facing","north"))
                crop=texture.crop(tuple(round(n*texture.size[i%2]) for i,n in enumerate(uv)))
                if not all(crop.size):continue
                tile=ImageEnhance.Brightness(crop).enhance(shade*(.86 if occlusion and face=="up" else 1))
                p,a,b=[tuple(t+k for t in self.project(*pt)) for pt in points]
                ux,uy=a[0]-p[0],a[1]-p[1];vx,vy=b[0]-p[0],b[1]-p[1];det=ux*vy-uy*vx
                tw,th=tile.size
                co=(tw*vy/det,-tw*vx/det,tw*(-p[0]*vy+p[1]*vx)/det,
                    -th*uy/det,th*ux/det,th*(p[0]*uy-p[1]*ux)/det)
                warped=tile.transform(im.size,Image.Transform.AFFINE,co,Image.Resampling.NEAREST)
                im.alpha_composite(warped)
        bbox=im.getbbox()
        return im.crop(bbox),(bbox[0]-k,bbox[1]-k)

    def draw(self,cells,w,h):
        p=self.project
        mins=[float("inf")]*2;maxs=[-float("inf")]*2
        for x,y,z in cells:
            for px,py in (p(x,y+1,z+1),p(x+1,y,z),p(x,y,z),p(x+1,y,z+1)):
                mins=[min(mins[0],px),min(mins[1],py)];maxs=[max(maxs[0],px),max(maxs[1],py)]
        ox,oy=19-mins[0],19-mins[1]
        im=Image.new("RGBA",(math.ceil(maxs[0]-mins[0])+40,math.ceil(maxs[1]-mins[1])+42))
        shadow=Image.new("RGBA",im.size);sd=ImageDraw.Draw(shadow)
        for x,y,z in cells:
            if y>0:continue
            xy=[p(x+i+.18,0,z+j+.25) for i,j in ((0,0),(1,0),(1,1),(0,1))]
            sd.polygon([(a+ox,b+oy+2) for a,b in xy],fill=(40,52,48,96))
        im.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(3)))
        for (x,y,z),(name,props) in sorted(cells.items(),key=lambda it:.5*it[0][0]-.87*it[0][2]+(.95 if self.steep else .65)*it[0][1]):
            if all(opaque(cells.get(pos,("",()))[0]) and pos in cells for pos in ((x+1,y,z),(x,y,z-1),(x,y+1,z))):
                continue
            over=(x,y+1,z) in cells
            spr,(a,b)=self.sprite(name,props,over)
            px,py=p(x,y,z);im.alpha_composite(spr,(round(px+ox+a),round(py+oy+b)))
        self.sprite.cache_clear()
        return ImageOps.contain(im,(w,h),Image.Resampling.LANCZOS)


def cutaway(cells,row):
    w,h,d=row["size_xyz"];name=row["id"].split("/")[-1]
    if name=="lighthouse":return {p:s for p,s in cells.items() if p[0]<=w//2 or p[2]>d*.62}
    if name in ("theatre","amphitheatre"):
        return {p:s for p,s in cells.items() if p[0]<w*.64 or p[2]>d*.45 or p[1]<2}
    if row["category"]=="infrastructure":return cells
    # Low horizontal cut exposes furniture, internal walls, pool edges, walkways and stair landings.
    height={"library":5,"palace":5,"temple":6,"bouleuterion":5,"stoa":3}.get(name,row["street_grade"]+2)
    return {p:s for p,s in cells.items() if p[1]<=height}


def main():
    ap=argparse.ArgumentParser(description=__doc__);ap.add_argument("client_jar",type=Path);ap.add_argument("out",type=Path)
    a=ap.parse_args();a.out.mkdir(parents=True,exist_ok=True)
    fonts=Path("C:/Windows/Fonts")
    def font(size,bold=False):return ImageFont.truetype(str(fonts/("msyhbd.ttc" if bold else "msyh.ttc")),size)
    tex=Textures(a.client_jar)
    for row in json.loads(CATALOG.read_text(encoding="utf8"))["templates"]:
        key=row["id"].split("atlantis/")[1]
        cells=blocks(TEMPLATES/(key+".nbt"));w,h,d=row["size_xyz"]
        sheet=Image.new("RGB",(1460,660),"#f4f0e5");draw=ImageDraw.Draw(sheet)
        draw.text((35,19),row["name_zh"],font=font(31,True),fill="#103f43")
        draw.text((36,69),row["name_en"]+"     ·     "+f"{w} × {d} × {h} 格",font=font(17),fill="#4b6464")
        draw.line((35,110,1425,110),fill="#adbdb5")
        draw.rectangle((733,111,1459,573),fill="#e6ebe2")
        for i,group in enumerate([cells,cutaway(cells,row)]):
            scale=max(14,min(40,round(980/max(w,d))))
            model=Renderer(tex,scale,bool(i)).draw(group,695,405)
            sheet.paste(model,(i*730+(730-model.width)//2,141+(405-model.height)//2),model)
        draw.text((35,119),"外观",font=font(17,True),fill="#366268")
        draw.text((755,119),"俯视" if key.startswith("infrastructure") else "剖视",font=font(17,True),fill="#366268")
        draw.text((35,577),row["design"],font=font(18),fill="#193e40")
        draw.text((35,612),row["ruin"],font=font(16),fill="#55706d")
        sheet.save(a.out/(key.split("/")[-1]+".jpg"),quality=93)


if __name__=="__main__":main()
