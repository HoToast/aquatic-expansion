"""Export the hand-authored Atlantis library for Minecraft Java 1.20.1 (stdlib only)."""
import argparse
import gzip
import json
from pathlib import Path
from struct import pack

import small
import medium
import large
import civic
import ruins
from masonry import MOD, MC, WATER, DIRECTIONS


HERE=Path(__file__).resolve().parent
DATA=HERE.parents[1]/"src/main/resources/data/aquatic_expansion"
TEMPLATES=DATA/"structures/atlantis"
CATALOG=DATA/"atlantis/template_catalog.json"
SANDSTONE={"white_sandstone","cut_white_sandstone","smooth_white_sandstone","trident_carved_white_sandstone",
           "meander_carved_white_sandstone","wave_carved_white_sandstone","white_sandstone_stairs",
           "smooth_white_sandstone_stairs","white_sandstone_slab","cut_white_sandstone_slab",
           "smooth_white_sandstone_slab","white_sandstone_wall"}
FURNISHINGS={"chest","barrel","decorated_pot","flower_pot"}
PIGMENTS={"white","orange","magenta","light_blue","yellow","lime","pink","gray","light_gray","cyan",
          "purple","blue","brown","green","red","black"}
VANILLA={"water","prismarine","prismarine_bricks","dark_prismarine","terracotta",*FURNISHINGS,
         "smooth_sandstone","cut_sandstone","smooth_sandstone_stairs","smooth_sandstone_slab",
         "cut_sandstone_slab","cut_red_sandstone","cut_red_sandstone_slab",
         *(c+s for c in PIGMENTS for s in ("_terracotta","_glazed_terracotta"))}


def designs():
    buildings=[small.house_01(),small.house_02(),small.house_03(),small.shop(),small.shrine(),small.warehouse(),
               small.fountain(),medium.domus(),medium.stoa(),medium.bouleuterion(),medium.lighthouse(),medium.thermae(),
               large.library(),large.temple(),large.theatre(),large.amphitheatre(),large.palace()]
    for p in buildings+civic.modules()+ruins.ruins():
        p.walls()
        yield p


def string(s):
    data=s.encode("utf8")
    return pack(">H",len(data))+data


def tag(kind,name,body):
    return bytes([kind])+string(name)+body


def sequence(kind,items):
    rows=list(items)
    return pack(">Bi",kind,len(rows))+b"".join(rows)


def integers(values):
    return sequence(3,(pack(">i",n) for n in values))


def block_entity(data):
    result=tag(8,"id",string(data["id"]))
    if "Items" in data: result+=tag(9,"Items",sequence(10,[]))
    if "sherds" in data: result+=tag(9,"sherds",sequence(8,map(string,data["sherds"])))
    return result+b"\0"


def write_nbt(p,size):
    palette=sorted(set(p.cells.values()))
    states=[]
    for name,props in palette:
        row=tag(8,"Name",string(name))
        if props:row+=tag(10,"Properties",b"".join(tag(8,k,string(v)) for k,v in props)+b"\0")
        states.append(row+b"\0")
    lookup={s:i for i,s in enumerate(palette)}
    entries=[]
    for pos,st in sorted(p.cells.items(),key=lambda item:(item[0][1],item[0][2],item[0][0])):
        row=tag(9,"pos",integers(pos))+tag(3,"state",pack(">i",lookup[st]))
        if pos in p.entities:row+=tag(10,"nbt",block_entity(p.entities[pos]))
        entries.append(row+b"\0")
    root=(tag(3,"DataVersion",pack(">i",3465))+tag(9,"size",integers(size))+tag(9,"palette",sequence(10,states))+
          tag(9,"blocks",sequence(10,entries))+tag(9,"entities",sequence(10,[]))+b"\0")
    return tag(10,"",root)


def record(p):
    height=max(y for x,y,z in p.cells)+1
    size=[p.width,height,p.depth]
    counts=dict(sorted(p.counts().items()))
    white=sum(n for k,n in counts.items() if k.removeprefix(MOD) in SANDSTONE)
    assert white>(len(p.cells)-counts.get(WATER,0))/2,(p.path,white,len(p.cells))
    for key in counts:
        assert key in {MOD+b for b in SANDSTONE} or key in {MC+b for b in VANILLA},(p.path,key)
    fixtures=[]
    for (x,y,z),(name,props) in sorted(p.cells.items()):
        if name.removeprefix(MC) in FURNISHINGS:
            assert (x,y-1,z) in p.cells,("unsupported furnishing",p.path,x,y,z)
            assert name!=MC+"chest" or (x,y+1,z) not in p.cells,("chest lid",p.path,x,y,z)
            fixtures.append(dict(block=name,pos=[x,y,z],facing=dict(props).get("facing")))
    for entry in p.entries:
        x,y,z=entry["surface"]
        side=entry["direction"]
        assert {"north":z==0,"east":x==p.width-1,"south":z==p.depth-1,"west":x==0}[side],(p.path,entry)
        for k in range(-(entry["width"]//2),entry["width"]//2+1):
            xx,zz=(x+k,z) if side in ("north","south") else (x,z+k)
            assert (xx,y,zz) in p.cells and (xx,y+1,zz) not in p.cells and (xx,y+2,zz) not in p.cells,(p.path,entry,k)
    for mark in p.landmarks:
        x,y,z=mark["feet"]
        assert (x,y-1,z) in p.cells and (x,y,z) not in p.cells and (x,y+1,z) not in p.cells,(p.path,mark)
    check_paths(p)
    above=[pos for pos in p.cells if pos[1]>p.entries[0]["surface"][1]]
    def bounds(coords):
        return [list(map(min,zip(*coords))),list(map(max,zip(*coords)))]
    return dict(id=MOD+"atlantis/"+p.path,name_zh=p.cn,name_en=p.en,category=p.path.split("/")[0],cost=p.cost,
                size_xyz=size,occupied_bounds=bounds(p.cells),above_grade_bounds=bounds(above) if above else None,
                street_grade=p.entries[0]["surface"][1],foundation_bottom=0,underground_rooms=[],
                clearance_xz=p.margin,terrain=p.terrain,environments=["coastal_land","tidal_shore","submerged_seabed"],
                entrances=p.entries,landmarks=p.landmarks,design=p.description,ruin=p.damage,
                white_sandstone_blocks=white,material_counts=counts,
                container_count=sum(f["block"] in (MC+"chest",MC+"barrel") for f in fixtures),
                decorated_pot_count=sum(f["block"]==MC+"decorated_pot" for f in fixtures),
                furnishings=fixtures)


def check_paths(p):
    # Conservative dry walking graph: two whole empty cells, at most one block of rise/drop.
    floor={(x,y+1,z) for (x,y,z),s in p.cells.items() if s[0]!=WATER
           and (x,y+1,z) not in p.cells and (x,y+2,z) not in p.cells}
    x,y,z=p.entries[0]["surface"]
    stack=[(x,y+1,z)]; walked=set(stack)
    while stack:
        x,y,z=stack.pop()
        for dx,dz in DIRECTIONS.values():
            for dy in (-1,0,1):
                step=x+dx,y+dy,z+dz
                if step not in floor or step in walked:continue
                if dy==1 and (x,y+2,z) in p.cells:continue
                if dy==-1 and (x+dx,y+1,z+dz) in p.cells:continue
                walked.add(step);stack.append(step)
    for mark in p.landmarks:
        assert tuple(mark["feet"]) in walked,(p.path,mark)
    for e in p.entries:
        x,y,z=e["surface"]
        assert (x,y+1,z) in walked,(p.path,e)
    # Broken spans must remain connected to a foundation, including all roof fragments.
    stack=[pos for pos in p.cells if pos[1]==0]; grounded=set(stack)
    while stack:
        x,y,z=stack.pop()
        for dx,dy,dz in ((1,0,0),(-1,0,0),(0,1,0),(0,-1,0),(0,0,1),(0,0,-1)):
            pos=x+dx,y+dy,z+dz
            if pos in p.cells and pos not in grounded:
                grounded.add(pos);stack.append(pos)
    assert len(grounded)==len(p.cells),(p.path,"isolated masonry",next(iter(set(p.cells)-grounded),None))


def build(check):
    records=[]
    for p in designs():
        row=record(p);records.append(row);raw=write_nbt(p,row["size_xyz"])
        path=TEMPLATES/(p.path+".nbt")
        if check:
            assert gzip.decompress(path.read_bytes())==raw,path
        else:
            path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(gzip.compress(raw,mtime=0))
        print(p.path,row["size_xyz"],len(p.cells))
    assert len({r["id"] for r in records})==32
    paths={str(p.relative_to(TEMPLATES).with_suffix("")).replace("\\","/") for p in TEMPLATES.rglob("*.nbt")}
    assert paths=={r["id"].split("atlantis/")[1] for r in records}
    doc=dict(schema=1,coordinates="x=east, y=up, z=south; inclusive bounds, dimensions in X/Y/Z; entrance surface is the centre floor block, feet one above; first entrance is primary",
             clearance="horizontal setback per edge in blocks, independent of template size",templates=records)
    data=json.dumps(doc,ensure_ascii=False,indent=2)+"\n"
    if check:assert CATALOG.read_text(encoding="utf8")==data
    else:CATALOG.parent.mkdir(parents=True,exist_ok=True);CATALOG.write_text(data,encoding="utf8")


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check",action="store_true",help="compare catalog and decompressed NBT against the plans")
    build(parser.parse_args().check)
