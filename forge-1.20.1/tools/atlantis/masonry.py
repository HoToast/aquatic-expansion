"""Drawing primitives for the Atlantis templates. Coordinates are (east, up, south)."""
from collections import Counter


MOD = "aquatic_expansion:"
MC = "minecraft:"
STONE, CUT, SMOOTH = [MOD+n for n in ("white_sandstone","cut_white_sandstone","smooth_white_sandstone")]
TRIDENT, KEY, WAVE = [MOD+n+"_carved_white_sandstone" for n in ("trident","meander","wave")]
RAW_SLAB, CUT_SLAB, SLAB = [MOD+n for n in ("white_sandstone_slab","cut_white_sandstone_slab","smooth_white_sandstone_slab")]
STAIRS = MOD+"smooth_white_sandstone_stairs"
WALL = MOD+"white_sandstone_wall"
BRICK, DARK = MC+"prismarine_bricks", MC+"dark_prismarine"
SAND, SAND_CUT = MC+"smooth_sandstone", MC+"cut_sandstone"
SAND_STAIR, SAND_SLAB, SAND_CUT_SLAB = [MC+s for s in ("smooth_sandstone_stairs","smooth_sandstone_slab","cut_sandstone_slab")]
RED_CUT, RED_CUT_SLAB = MC+"cut_red_sandstone", MC+"cut_red_sandstone_slab"
RED, CLAY, OCHRE, BLUE, CYAN, LIGHT = [MC+n+"_terracotta" for n in ("red","orange","yellow","blue","cyan","light_blue")]
WATER = MC+"water"
DIRECTIONS = {"north":(0,-1),"east":(1,0),"south":(0,1),"west":(-1,0)}


def state(name, **props):
    return name, tuple(sorted((k,str(v)) for k,v in props.items()))


def slab(material=SLAB, top=False):
    return state(material, type="top" if top else "bottom", waterlogged="false")


def stair(facing, material=STAIRS, top=False):
    return state(material, facing=facing, half="top" if top else "bottom", shape="straight", waterlogged="false")


def glazed(color, x, z):
    # Four rotations repeat about the centre of each 2x2 rosette.
    facing = (("north","east"),("west","south"))[z % 2][x % 2]
    return state(MC+color+"_glazed_terracotta", facing=facing)


def wall():
    return state(WALL, up="true", north="none", south="none", east="none", west="none", waterlogged="false")


class Plan:
    def __init__(self, path, cn, en, cost, width, depth, description, damage, *, margin=1, terrain="平整台地"):
        self.path, self.cn, self.en, self.cost = path, cn, en, cost
        self.width, self.depth = width, depth
        self.description, self.damage, self.margin, self.terrain = description, damage, margin, terrain
        self.cells, self.entities = {}, {}
        self.entries, self.landmarks = [], []

    def put(self, x, y, z, value):
        assert 0 <= x < self.width and 0 <= z < self.depth and y >= 0, (self.path,x,y,z,value)
        pos = x,y,z
        self.entities.pop(pos,None)
        if value is None:
            self.cells.pop(pos,None)
        else:
            self.cells[pos] = state(value) if isinstance(value,str) else value

    def rect(self,x0,z0,x1,z1,y,value):
        for z in range(z0,z1+1):
            for x in range(x0,x1+1):
                self.put(x,y,z,value)

    def box(self,x0,z0,x1,z1,y0,y1,value):
        for y in range(y0,y1+1):
            self.rect(x0,z0,x1,z1,y,value)

    def rim(self,x0,z0,x1,z1,y,value):
        self.rect(x0,z0,x1,z0,y,value)
        self.rect(x0,z1,x1,z1,y,value)
        self.rect(x0,z0+1,x0,z1-1,y,value)
        self.rect(x1,z0+1,x1,z1-1,y,value)

    def room(self,x0,z0,x1,z1,base,top):
        for y in range(base+1,top+1):
            self.rim(x0,z0,x1,z1,y,CUT if y==top else STONE)

    def line(self, x, z, axis, count, y, value):
        self.rect(x,z,x+(count-1 if axis=="x" else 0),z+(count-1 if axis=="z" else 0),y,value)

    def arch(self, x, z, axis, width, base, height, *, trim=CUT, key=KEY):
        """Carve a stepped arch; (x,z) is the first clear cell, not a pier."""
        for i in range(-1,width+1):
            xx, zz = x+(i if axis=="x" else 0), z+(i if axis=="z" else 0)
            if i in (-1,width):
                self.box(xx,zz,xx,zz,base+1,base+height-1,trim)
                self.put(xx,base+height-1,zz,key)
            else:
                rise = min(2,(width-1)//2, i, width-1-i)
                crown = base+height+rise
                self.box(xx,zz,xx,zz,base+1,crown-1,None)
                self.put(xx,crown,zz,key if 2*i==width-1 else trim)
                if rise<min(2,(width-1)//2):
                    self.put(xx,crown+1,zz,trim)

    def window(self,x,z,axis,width,sill,height):
        for i in range(width):
            xx, zz = x+(i if axis=="x" else 0), z+(i if axis=="z" else 0)
            self.put(xx,sill,zz,CUT)
            self.box(xx,zz,xx,zz,sill+1,sill+height,None)
            self.put(xx,sill+height+1,zz,CUT)

    def arched_window(self,x,z,axis,width,sill,height,*,mullion=False):
        """A raised Roman light. Inverted springers ease the two shoulders into the arch."""
        assert axis in ("x","z") and width in (3,5) and height >= 2
        self.window(x,z,axis,width,sill,height)
        for i in range(width):
            xx,zz=x+(i if axis=="x" else 0),z+(i if axis=="z" else 0)
            crown=sill+height
            if i in (0,width-1):
                outer=("west","east") if axis=="x" else ("north","south")
                self.put(xx,crown,zz,stair(outer[i!=0],top=True))
            else:
                self.put(xx,crown+1,zz,None)
                self.put(xx,crown+2,zz,CUT)
            if mullion and 2*i==width-1:
                for y in range(sill+1,crown+2):
                    self.put(xx,y,zz,wall())

    def column(self,x,z,base,cap,*,motif=KEY,wide=False,broken=False):
        self.put(x,base+1,z,CUT)
        for y in range(base+2,cap):
            self.put(x,y,z,SMOOTH if wide else wall())
        self.put(x,cap,z,slab(RAW_SLAB) if broken else motif)
        if wide:
            for dx,dz in DIRECTIONS.values():
                self.put(x+dx,base+1,z+dz,slab(CUT_SLAB))
                if not broken:
                    self.put(x+dx,cap,z+dz,slab(CUT_SLAB,True))

    def gable(self,x0,z0,x1,z1,eave,*,color=SAND,pitch=2,axis="z",pediments=True,
              ridge=SAND_CUT_SLAB,eave_trim=CUT_SLAB):
        """Pitched stone courses. Stair treads face uphill; the surviving pediment backs the edge."""
        for x in range(x0,x1+1):
            for z in range(z0,z1+1):
                side = min(x-x0,x1-x) if axis=="z" else min(z-z0,z1-z)
                across = x1-x0 if axis=="z" else z1-z0
                end = z in (z0,z1) if axis=="z" else x in (x0,x1)
                y = eave + side//pitch
                if end and pediments:
                    self.box(x,z,x,z,eave,y-1,SMOOTH)
                if side and side%pitch==0:
                    self.put(x,y-1,z,SMOOTH if end else color)
                face=color
                if side==0:
                    face=slab(eave_trim,True)
                elif side%pitch==0 and side!=across//2:
                    high=("east" if x-x0<x1-x else "west") if axis=="z" else ("south" if z-z0<z1-z else "north")
                    face=stair(high,SAND_STAIR)
                self.put(x,y,z,face)
                if side==across//2:
                    self.put(x,y+1,z,slab(ridge))

    def breach(self,x,z,rx,rz,bottom):
        # A single coherent fracture with a descending lip. Keep floor and room fittings.
        for (px,py,pz) in list(self.cells):
            d = ((px-x)/rx)**2+((pz-z)/rz)**2
            if d <= 1 and py >= bottom+int(2*d):
                self.put(px,py,pz,None)

    def basin(self,x0,z0,x1,z1,floor):
        """Cut into an existing foundation; the coping and bed retain water on dry land."""
        self.rect(x0,z0,x1,z1,floor-1,BRICK)
        self.rim(x0,z0,x1,z1,floor,WAVE)
        for z in range(z0+1,z1):
            for x in range(x0+1,x1):
                self.put(x,floor-1,z,glazed("cyan",x,z))
                self.put(x,floor,z,state(WATER,level=0))

    def mosaic(self,x0,z0,x1,z1,y,*,color="light_blue"):
        self.rect(x0,z0,x1,z1,y,SMOOTH)
        self.rim(x0,z0,x1,z1,y,DARK)
        cx,cz=(x0+x1)//2,(z0+z1)//2
        for x in range(x0+1,x1):
            for z in range(z0+1,z1):
                d = abs(x-cx)+abs(z-cz)
                if d <= 1 or d == max(2,min(x1-x0,z1-z0)//2-1):
                    self.put(x,y,z,glazed(color,x,z))

    def vessel(self,x,y,z,kind="decorated_pot",facing="north",pattern="angler"):
        name = MC+kind
        props = {}
        data = {}
        if kind == "decorated_pot":
            props=dict(facing=facing,waterlogged="false",cracked="false")
            data["sherds"]=[MC+"brick",MC+pattern+"_pottery_sherd",MC+"brick",MC+pattern+"_pottery_sherd"]
        elif kind=="chest":
            props=dict(facing=facing,type="single",waterlogged="false")
            data["Items"]=[]
        elif kind=="barrel":
            props=dict(facing=facing,open="false")
            data["Items"]=[]
        self.put(x,y,z,state(name,**props))
        if kind!="flower_pot":
            self.entities[x,y,z]={"id":name,**data}

    def entry(self,facing,x,y,z,width):
        self.entries.append(dict(direction=facing,surface=[x,y,z],width=width))

    def mark(self,name,x,y,z):
        self.landmarks.append(dict(name=name,feet=[x,y,z]))

    def walls(self):
        # Straight railing links, independent shaft posts and end posts. Rotation swaps all four side keys.
        for (x,y,z), s in self.cells.copy().items():
            if s[0]!=WALL:
                continue
            links={}
            for direction,(dx,dz) in DIRECTIONS.items():
                n=self.cells.get((x+dx,y,z+dz))
                solid=n and (n[0]==WALL or n[0] in (STONE,SMOOTH,CUT,KEY,WAVE,TRIDENT,BRICK,DARK))
                links[direction]="low" if solid else "none"
            dirs={d for d,v in links.items() if v!="none"}
            post=dirs not in ({"north","south"},{"east","west"}) or (x,y+1,z) in self.cells
            self.cells[x,y,z]=state(WALL,up=str(post).lower(),waterlogged="false",**links)

    def counts(self):
        return Counter(s[0] for s in self.cells.values())


def paving(plan,x0,z0,x1,z1,y=0):
    plan.rect(x0,z0,x1,z1,y,SMOOTH)
    plan.rim(x0,z0,x1,z1,y,CUT)


def portal_steps(plan,cx,z,width,tiers):
    for i in range(tiers):
        plan.rect(cx-width//2,z+i,cx+width//2,z+i,i+1,stair("south"))
        if i:
            plan.box(cx-width//2,z+i,cx+width//2,z+i,1,i,STONE)


def bench(plan,x,z,axis,n,y,facing):
    plan.line(x,z,axis,n,y,stair(facing))


def outward(dx,dz):
    if abs(dx)>abs(dz):
        return "east" if dx>0 else "west"
    return "south" if dz>0 else "north"
