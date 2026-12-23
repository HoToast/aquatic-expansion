"""Author submerged submarine shells and validate two-block-high swimming routes.

Run with Python 3.10+ from any directory. No mod code or world generation hooks.
Coordinates inside a hull: x from axis, y from shaft, z from bow towards screw.
"""
import argparse
import gzip
import json
import sys
from collections import Counter, deque
from itertools import pairwise
from math import sin, cos, sqrt
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "atlantis"))
from build import write_nbt  # Shared Java 1.20.1 template encoder (also read by 1.21.1)
from masonry import MC, MOD, state, DIRECTIONS

WATER = state(MC+"water", level=0)
BAR = state(MC+"iron_bars", waterlogged="true")
WINDOW = state(MC+"glass")
LAMP = state(MC+"redstone_lamp", lit="false")
CORROSION_PREFIXES = ["", "exposed_", "weathered_", "oxidized_"]
DIRS = [(1,0,0),(-1,0,0),(0,1,0),(0,-1,0),(0,0,1),(0,0,-1)]


def metal(age, kind="steel_plate", **props):
    # Only fresh full blocks use the _block suffix in SteelBlocks.Variant.
    if age == 0 and kind in ("steel", "steel_plate"):
        kind += "_block"
    return state(MOD + CORROSION_PREFIXES[age] + kind, **props)


def slab(age=2, top=False):
    return metal(age, "steel_plate_slab", type="top" if top else "bottom", waterlogged="true")


def step(face, age=2, top=False):
    return metal(age, "steel_plate_stairs", facing=face, half="top" if top else "bottom",
                 shape="straight", waterlogged="true")


def piston(face):
    return state(MC+"piston", facing=face, extended="false")


def gauge(face):
    return state(MC+"observer", facing=face, powered="false")


def spindle(face):
    return state(MC+"lightning_rod",facing=face,powered="false",waterlogged="true")


def towards_center(x):
    return "east" if x < 0 else "west"


def neighbors(p):
    x,y,z = p
    for dx,dy,dz in DIRS:
        yield x+dx,y+dy,z+dz


class Hull:
    def __init__(self, name, beam, length, frames, ribs, walls, tower):
        self.name, self.beam, self.length = name, beam, length
        self.frames, self.ribs, self.walls, self.tower = frames, ribs, walls, tower
        self.cells, self.entities, self.fixtures = {}, {}, {}
        self.split = name == "severed"
        self.short = name == "breached"
        self.axis = 5 if self.split else 4

    def pos(self,x,y,z):
        # The keel shears one block down and two to starboard at the break.
        dx = (1 if z >= 34 else -1) if self.split else 0
        return self.beam//2+dx+x, self.axis+y-int(self.split and z >= 34), z

    def put(self,x,y,z,block):
        self.cells[self.pos(x,y,z)] = block

    def fixture(self,role,x,y,z,name="chest"):
        pos = self.pos(x,y,z)
        assert role not in self.fixtures and pos not in self.entities
        facing = towards_center(x)
        if name == "chest":
            block = state(MC+name, facing=facing, type="single", waterlogged="true")
            entity = MC+name
        else:
            block = state(MOD+name, facing=facing, lit="false")
            entity = MOD+"supply_machine"
        self.put(x,y-1,z,metal(2))
        self.put(x,y,z,block)
        self.put(x,y+1,z,WATER)
        self.fixtures[role] = pos
        self.entities[pos] = dict(id=entity, Items=[])

    def age(self,x,y,z):
        # Long run-off stains, tide line around the lower hull and the ballast tanks.
        t = z + self.length
        n = sin(t*.39+x*.36)+.65*cos(t*.19-y*.65)+.38*sin(1.23*y+.82*x+.1*t)-.15*y
        return 3 if n > .18 else (1 if n < -1.68 else 2)

    def skin(self):
        # Hand-lofted sections. Interpolate horizontal and vertical radii separately.
        body = set()
        for (a,w,h),(b,r,k) in pairwise(self.frames):
            for z in range(a,b+1):
                f = (z-a)/(b-a)
                rx,ry = w+(r-w)*f, h+(k-h)*f
                for y in range(-int(ry),int(ry)+1):
                    half = int(rx*sqrt(max(0,1-(y/ry)**2)))
                    body.update((x,y,z) for x in range(-half,half+1))
        for x,y,z in sorted(body):
            rib = z in self.ribs
            age = self.age(x,y,z)
            # A backing layer at diagonals ties curved plates together face to face.
            edge = any((x+dx,y+dy,z+dz) not in body
                       for dx in (-1,0,1) for dy in (-1,0,1) for dz in (-1,0,1))
            outer = (x+(1 if x>0 else -1),y,z) not in body
            shoulder = (x,y+(1 if y>0 else -1),z) not in body
            if edge:
                s = metal(age,"steel" if rib or y == 0 or z < 4 else "steel_plate")
                if outer and shoulder and abs(x)>=2 and abs(y)>=2 and not rib:
                    s = step(towards_center(x),age,y<0)
            elif y <= -2:
                s = metal(2 if y == -2 and abs(x)<2 else age,
                          "steel_plate" if y == -2 and (abs(x) != 1 or rib) else "steel")
            elif z in self.walls and not (abs(x)<=1 and y<=1):
                s = metal(1 if abs(x)==2 else 2)
            elif rib and (abs(x)>=3 or y>=2):
                s = metal(1,"steel")
            else:
                s = WATER
            self.put(x,y,z,s)
        # Open companionway beside an intact watertight door. No power required.
        for i,z in enumerate(self.walls):
            side = 1 if i%2 else -1
            for x in (-1,0,1):
                self.put(x,1,z,metal(1 if x==side else 2))
            for y in (-1,0):
                self.put(0,y,z,metal(2,"steel"))
                self.put(side,y,z,state(MC+"iron_door", facing="north", open="false",
                    half="upper" if y==0 else "lower", hinge="left" if side<0 else "right", powered="false"))
                self.put(-side,y,z,WATER)
            self.put(0,0,z,LAMP)

    def bow(self):
        # Hydroplane fairings, recessed bow sensors and paired flood ports.
        for sign in (-1,1):
            for x in (0,1):
                self.put(sign*x,0,0,gauge("north") if x else metal(2,"steel"))
            for z in range(4,8):
                self.put(sign*3,0,z,metal(3,"steel"))
                self.put(sign*3,1,z, BAR if z in (5,6) else metal(2))
            if self.short and sign>0:
                continue
            for z in range(6,11):
                self.put(sign*4,-1,z,metal(2))
                if z>6:
                    self.put(sign*5,-1,z,slab(1 if z==7 else 2,True))

    def trim(self):
        # Recessed portholes with steel frames. Damage can still tear out individual windows.
        groups = [(14,17),(21,23),(32,35)] if not self.split else [(13,17),(21,25),(45,49)]
        for side in (-1,1):
            for a,b in groups:
                for z in range(a,b+1):
                    x = (5 if self.split else 4)*side
                    self.put(x,1,z,WINDOW if a<z<b else metal(1,"steel"))
                    if not self.split:
                        self.put(x+side,0,z,slab(2 if z!=b else 1,True))
                    if z in (a,b):
                        self.put(x,0,z,metal(1,"steel"))
            # Distinct foreplanes wrap around the shoulders of the forward ballast tanks.
            if not self.short or side<0:
                for z in range(6,11):
                    self.put(side*4,1,z,metal(1 if z==6 else 2,"steel"))
                    self.put(side*5,1,z,slab(2))
                    if z!=10:
                        self.put(side*5,-1,z,WATER)
        # The long boat has two recessed deck hatches and a maintenance gallery.
        if self.split:
            for z in (10,46):
                for i in range(3):
                    for x in (-1,1):
                        self.put(x,5,z+i,slab(1))
                    self.put(0,5,z+i,BAR)
            for z in range(7,14):
                for x in (2,3):
                    self.put(x,2,z,slab(2,True))
                if z not in (10,11):
                    self.put(2,3,z,BAR)
            for x in (-3,3):
                for z in range(39,44):
                    self.put(x,2,z,metal(1) if z%2 else BAR)

    def stern(self):
        tail = self.length-1
        # Swept rudder and diving planes. Short hull lost its starboard stabilizer.
        for i in range(8):
            z = tail-9+i
            height = [2,3,4,5,6,6,4,2][i]
            if self.short:
                height = [2,3,4,3,2,1,1,1][i]
            for v in range(1,height+1):
                self.put(0,v,z,step("south",1) if v==height and i<5 else metal(2 if i<5 else 3))
            for v in range(1,min(4,height)+1):
                self.put(0,-v,z,metal(3))
            if i in (1,2,3,4,5):
                for side in (-1,1):
                    reach = (2,3,4,5,5)[i-1]
                    if self.short and side==1:
                        reach = 2
                    for j in range(1,reach+1):
                        self.put(side*j,0,z,slab(2) if j==reach else metal(3 if i>2 else 2))
        # Shaft, hub and four scimitar-shaped blades.
        self.put(0,0,tail-2,piston("south"))
        self.put(0,0,tail-1,metal(1,"steel"))
        self.put(0,0,tail,metal(2))
        for arm in range(3 if self.short else 4):
            for x,y in ((1,0),(2,0),(2,1)):
                for _ in range(arm):
                    x,y = -y,x
                self.put(x,y,tail-1,metal(1 if abs(x)+abs(y)>1 else 2,"steel"))

    def sail(self):
        p = self.put
        t,h = self.tower,self.axis
        # Dorsal maintenance spine and intake bars. Open vertical trunk at the helm.
        for z in range(8,self.length-13):
            if self.split and 28<=z<=39:
                continue
            if self.pos(0,h,z) not in self.cells:
                continue
            if not t-5<=z<=t+5:
                p(0,h+1,z,slab(self.age(0,h,z)))
                if z%6 in (0,1,2):
                    for x in (-1,1):
                        p(x,h,z,BAR)
        high = 4 if self.short else (6 if self.split else 5)
        for dy in range(1,high+1):
            for dz in range(-4,6):
                if dz < -4+(dy>=2)+(dy>=5) or dz>5-(dy>=2)-(dy>=4)-(dy>=6):
                    continue
                span = 0 if dz in (-4,5) else (2 if dy<=2 and -2<=dz<=2 else 1)
                for x in range(-span,span+1):
                    block = metal(self.age(x,dy,t+dz),"steel" if dy==high-1 else "steel_plate")
                    if dy==high-1 and (dz<=-2 or (abs(x)==span and dz<=1)):
                        block = WINDOW
                    if x==0 and dz in (0,1):
                        block = WATER
                    p(x,h+dy,t+dz,block)
        for y in range(2,h+1):
            for z in (t,t+1):
                p(0,y,z,WATER)
        # Open bridge combing, optical head and thin aerials.
        for dz in range(-2,3):
            for x in (-1,1):
                p(x,h+high+1,t+dz,BAR if dz in (-1,0,1) else slab(2))
        for i in range(1,4):
            p(0,h+high+i,t-1,metal(2,"steel") if i==1 else BAR)
        p(0,h+high+4,t-1,gauge("north"))
        for i in (1,2):
            p(0,h+high+i,t+2,BAR)
        p(0,h+high+3,t+2,spindle("up"))
        if self.split:
            for x in (-4,-3,-2,2,3,4):
                for dz in (-1,0):
                    p(x,h+2,t+dz,slab(2,True))

    def bridge(self):
        p,t = self.put,self.tower
        # Wrap-around instrument bank facing aft. Two shoulders leave the hatch clear.
        for x in range(-2,3):
            p(x,-1,t-3,metal(1,"steel"))
            p(x,0,t-3, LAMP if abs(x)==1 else gauge("south"))
            p(x,1,t-3,slab(2))
            p(x,-1,t-2,metal(2))
            if abs(x)==1:
                p(x,0,t-2,spindle("up"))
            elif x==0:
                p(x,-1,t-2,gauge("up"))
            else:
                p(x,0,t-2,step("north",1))
            if self.split and abs(x)<2:
                p(x,1,t-3,gauge("south") if x else LAMP)
                p(x,2,t-3,slab(1))
        for side in (-1,1):
            for dz in (-1,0,1):
                p(3*side,-1,t+dz,metal(1))
                p(3*side,0,t+dz,gauge(towards_center(side)) if dz==0 else metal(2,"steel"))
            p(2*side,0,t-1,spindle(towards_center(side)))
            p(2*side,1,t+1,BAR)
            p(2*side,2,t+1,metal(2))
            p(3*side,1,t+1,metal(2))
        self.fixture("core",-2,-1,t+2)
        p(2,-1,t+2,step("north",1))

    def life(self,z,side):
        p = self.put
        for s in (-1,1):
            for d in (-2,2):
                for y in (-1,0,1):
                    p(2*s,y,z+d,metal(1,"steel") if y==-1 else BAR)
                p(2*s,2,z+d,metal(2))
            for d in (-1,0,1):
                p(s*3,-1,z+d,metal(2))
                p(s*3,0,z+d,piston("up"))
                p(s*3,1,z+d,metal(1,"steel"))
                p(s*2,2,z+d,slab(2,True))
        self.fixture("air_compressor",side*2,-1,z,"air_compressor")
        p(2*side,0,z-1,spindle(towards_center(side)))
        p(-2*side,-1,z,metal(2))
        p(-2*side,0,z,LAMP)

    def engine(self,z,side):
        p = self.put
        for d in range(-3,4):
            for s in (-1,1):
                p(3*s,-1,z+d,metal(3))
                p(3*s,0,z+d,piston(towards_center(s)) if d%2 else metal(1))
                p(3*s,1,z+d,metal(1,"steel"))
                p(s*2,2,z+d,metal(2) if d%2 else BAR)
                if abs(d)==2:
                    for y in (-1,0,1):
                        p(s*2,y,z+d,BAR if y==1 else piston("up"))
        self.fixture("oil_refinery",2*side,-1,z,"oil_refinery")
        self.fixture("industrial",-2*side,-1,z+1)
        for x in (-1,0,1):
            p(x,0,z+4,piston("north"))
            p(x,-1,z+4,metal(2))
        for d in (-1,0,1):
            p(0,2,z+d,BAR)
        for x in (-1,1):
            p(x,2,z,metal(1))

    def stores(self,z,side,role):
        for dz in (-1,1):
            for y in (-1,0,1):
                self.put(2*side,y,z+dz, metal(2) if y==-1 else BAR)
            self.put(2*side,2,z+dz,metal(2))
        self.put(2*side,2,z,slab(1,True))
        self.fixture(role,2*side,-1,z)

    def damage(self):
        # Torn plates specified as irregular vertical runs, never a random erosion pass.
        p = self.put
        def tear(side,z,profile,depth=3):
            for i,(low,high) in enumerate(profile):
                for x in range(depth,self.beam//2+1):
                    for y in range(low,high+1):
                        if self.pos(x*side,y,z+i) in self.cells:
                            p(x*side,y,z+i,WATER)
        if self.short:
            tear(1,9,[(1,2),(0,2),(-1,2),(-1,3),(-2,3),(-1,3),(0,2)])
            tear(1,16,[(1,3),(-1,4),(-1,4),(-2,4),(-2,3),(-1,3),(-1,2),(-1,2),
                       (-2,3),(-1,3),(0,2),(1,1)])
            tear(-1,30,[(0,1),(-1,1),(-1,2),(-1,1),(0,0)])
            # Snapped fairwater: missing aft half, twisted pillars and a sloping obstruction.
            for z in range(11,20):
                for x in range(-2,3):
                    for y in range(5+max(0,min(4,16-z-x)),14):
                        self.cells.pop(self.pos(x,y,z),None)
            for z in (12,13):
                p(-1,8,z,BAR)
            for z in (12,17,22,26):
                for y in range(-2,3 if z==22 else 1):
                    p(4,y,z,metal(1) if y<0 else BAR)
                p(3,3,z,metal(2))
                p(3,2,z,BAR)
            for x in range(-3,3):
                for y in range(-1,2-abs(x)//2):
                    p(x,y,18+int(x>=0),metal(3) if y<=0 else BAR)
                p(x,-1,19 if x<0 else 18,slab(2))
            p(2,0,19,step("west",2))
        elif self.split:
            # One bounding box, offset stern. Broken ribs and pipes run out past both lips.
            for pos in list(self.cells):
                x,y,z = pos
                a = 30 + round(1.3*sin(.8*x+.51*y)) - int(y>6)
                b = 36 + round(1.3*cos(.82*x-.6*y)) + int(y>6)
                if a<z<b:
                    del self.cells[pos]
            for x,y,z,n,d in [(-3,1,28,5,1),(2,-2,28,4,1),(0,3,28,4,1),
                              (3,0,38,5,-1),(-3,-2,38,4,-1),(-1,2,38,4,-1)]:
                for i in range(n):
                    p(x,y,z+d*i,BAR if i>1 else metal(1))
            for z in (28,38):
                for x in (-3,3):
                    for y in range(-1,3):
                        p(x,y,z,metal(2) if y!=0 else piston("south" if z==28 else "north"))
                for x in range(-3,4):
                    p(x,3,z,metal(1) if x%2 else BAR)
            tear(-1,7,[(0,1),(-1,2),(-1,1),(0,1)])
            tear(1,49,[(-1,0),(-1,2),(-1,2),(1,2)])
        else:
            tear(1,8,[(0,0),(-1,1),(-1,2),(0,1)],3)
            tear(-1,26,[(1,2),(-1,2),(-1,1),(-1,0),(0,0)])
            tear(1,35,[(0,1),(-1,1),(-1,2),(0,1)])
            tear(-1,44,[(0,0),(-1,1),(0,1)],2)
            for z in (25,30):
                for y in (0,1):
                    p(-4,y,z,BAR)
            p(-3,2,26,step("east",2,True))
        # Narrow split across the top of the bow.
        for z,x in [(1,0),(2,0),(2,-1),(3,-1)]:
            for y in range(1,5):
                if self.pos(x,y,z) in self.cells:
                    p(x,y,z,WATER)

    def check_bridge(self, seen):
        assert self.pos(0,-1,self.tower) in seen
        assert all(self.pos(0,y,self.tower) in seen for y in range(0,self.axis+5))

    def finish(self):
        for (x,y,z),s in list(self.cells.items()):
            if s==BAR:
                links = {k:str(self.cells.get((x+dx,y,z+dz),WATER)!=WATER).lower()
                         for k,(dx,dz) in DIRECTIONS.items()}
                self.cells[x,y,z] = state(MC+"iron_bars",waterlogged="true",**links)
        solids = {p for p,s in self.cells.items() if s!=WATER}
        components = []
        while solids:
            stack = [solids.pop()]
            group = set(stack)
            while stack:
                for q in neighbors(stack.pop()):
                    if q in solids:
                        solids.remove(q)
                        stack.append(q)
                        group.add(q)
            components.append(group)
        components.sort(key=len,reverse=True)
        assert len(components)==1+self.split, [sorted(c)[:12] for c in components[1:]]
        # Flood fill from open water. Require two vertical cells at all times, including
        # approaches to chest lids and machine fronts, treating bars and doors as solid.
        self.size = (self.beam, max(y for x,y,z in self.cells)+1, self.length)
        assert all(0<=v<m for pos in self.cells for v,m in zip(pos,self.size))
        def wet(p):
            return self.cells.get(p,WATER)==WATER
        queue = deque([(-1,1,1)])
        seen = set(queue)
        while queue:
            for q in neighbors(queue.popleft()):
                x,y,z = q
                if q in seen or not (-1<=x<=self.beam and 0<=y<=self.size[1] and -1<=z<=self.length):
                    continue
                if wet(q) and wet((x,y+1,z)):
                    queue.append(q)
                    seen.add(q)
        expected = {"core", "industrial", "oil_refinery", "air_compressor"}
        stores = 3 if self.split else (1 if self.short else 2)
        expected.update(f"storage_{i+1}" for i in range(stores))
        assert set(self.fixtures) == expected
        assert set(self.fixtures.values()) == set(self.entities)
        for role,pos in self.fixtures.items():
            x,y,z = pos
            name,props = self.cells[pos]
            assert name == (MOD+role if role in ("oil_refinery","air_compressor") else MC+"chest")
            entity_id = name if name == MC+"chest" else MOD+"supply_machine"
            assert self.entities[pos] == dict(id=entity_id, Items=[])
            assert wet((x,y+1,z)) and not wet((x,y-1,z)),role
            dx,dz = DIRECTIONS[dict(props)["facing"]]
            assert (x+dx,y,z+dz) in seen, (role,pos)
        self.check_bridge(seen)
        counts = Counter(s[0] for s in self.cells.values())
        allowed = {MC+s for s in ("iron_door","iron_bars","glass","observer","piston",
                                   "redstone_lamp","lightning_rod","water","chest")}
        allowed |= {MOD+"oil_refinery",MOD+"air_compressor"}
        allowed |= {metal(a,k)[0] for a in range(4) for k in
                    ("steel","steel_plate","steel_plate_stairs","steel_plate_slab")}
        assert not counts.keys()-allowed
        return dict(id=MOD+"submarine_wreck/"+self.name,size_xyz=self.size,solid=sum(map(len,components)),
                    connected_parts=list(map(len,components)),fixtures=self.fixtures,counts=dict(sorted(counts.items())))


class RolledHull(Hull):
    """Quarter-turn about the keel, then refit blocks that must remain upright."""

    def __init__(self, source):
        self.name = source.name + "_rolled"
        self.beam = max(y for x,y,z in source.cells)+1
        self.length, self.axis, self.tower = source.length, source.axis, source.tower
        self.short, self.split = source.short, source.split
        self.walls = source.walls
        self.cells, self.fixtures, self.entities = {}, {}, {}
        # Leave the torn flank of the breached boat facing the surface.
        self.side = -1 if self.short else 1
        self.center = self.axis if self.side == 1 else self.beam-1-self.axis
        east, west = ("east","west") if self.side == 1 else ("west","east")
        rotate = {"up":east, "down":west, east:"down", west:"up",
                  "north":"north", "south":"south"}
        for (x,y,z),(name,props) in source.cells.items():
            ox,oy,_ = source.pos(0,0,z)
            # Ground both halves independently. The lowest projecting fins fold
            # against the hull instead of holding the wreck off the seabed.
            row = self.side*(ox-x)
            if row < -self.axis:
                continue
            pos = self.pos(self.side*(y-oy),row,z)
            p = dict(props)
            if (x,y,z) in source.entities or name == MC+"iron_door":
                self.cells[pos] = WATER
                continue
            if name == MC+"iron_bars":
                self.cells[pos] = BAR  # reconnect after all repairs
                continue
            if name.endswith("_stairs"):
                # The half and the riser exchange roles on the curved shell.
                riser = rotate[p["facing"]]
                if riser in ("up","down"):
                    p["facing"] = east if p["half"] == "top" else west
                    p["half"] = "top" if riser == "up" else "bottom"
                else:
                    p["half"] = "top" if row < 0 else "bottom"
            elif name.endswith("_slab"):
                # Minecraft has no vertical slabs. Seat the trim on its inner edge.
                p["type"] = "top" if row < 0 else "bottom"
            elif "facing" in p:
                p["facing"] = rotate[p["facing"]]
            self.cells[pos] = state(name,**p)

        self.refit(source)
        for block in (MC+"glass", MC+"lightning_rod", MC+"iron_door"):
            assert sum(s[0]==block for s in self.cells.values()) == sum(
                s[0]==block for s in source.cells.values()), (self.name, block)

    def pos(self,x,y,z):
        # Keep the original keel step as a lateral offset at the fracture.
        return self.center + x - int(self.split and z >= 34), self.axis+y, z

    def refit(self,source):
        # Rehang each door in the partition and keep a two-block swim bypass.
        for z in self.walls:
            x = -self.side
            self.put(x,-2,z,metal(2))
            for y,half in ((-1,"lower"),(0,"upper")):
                self.put(x,y,z,state(MC+"iron_door",facing="north",open="false",
                                     half=half,hinge="left" if x<0 else "right",powered="false"))
                self.put(0,y,z,WATER)
            self.put(x,1,z,metal(1))
            self.put(0,1,z,LAMP)

        # The old vertical trunk is now a horizontal hatch. Widen it downwards
        # and move the lower bridge windows into the surviving upper coaming.
        for z in (self.tower,self.tower+1):
            for x in self.hatch_span():
                pos = self.pos(x,-1,z)
                if self.cells.get(pos)==WINDOW:
                    self.put(x-self.side,1,z,WINDOW)
                if pos in self.cells:
                    self.cells[pos] = WATER

        # Retain the longitudinal stations. Re-seat high-side fixtures on a
        # shelf one block lower for lid clearance, all fronts toward the aisle.
        for role,(x,_,z) in source.fixtures.items():
            height = -2 if (x-source.pos(0,0,z)[0])*self.side>0 else 1
            name = role if role in ("air_compressor","oil_refinery") else "chest"
            self.fixture(role,-self.side,height,z,name)

    def hatch_span(self):
        return range(0,self.beam-self.center if self.side==1 else -self.center-1,self.side)

    def check_bridge(self, seen):
        for z in (self.tower,self.tower+1):
            for x in self.hatch_span():
                assert self.pos(x,-1,z) in seen
        for z in self.walls:
            assert self.pos(0,-1,z) in seen
        # The severed stern has its own contact patch on a level seabed.
        for first,last in ([(0,34),(34,self.length)] if self.split else [(0,self.length)]):
            assert any(y==0 and first<=z<last and s!=WATER for (x,y,z),s in self.cells.items())


def designs():
    a = Hull("sunken",11,54,[(0,1.5,1.4),(2,3.2,3.1),(6,4.2,4.1),(13,4.75,4.55),
              (33,4.75,4.55),(39,4.2,4.1),(45,2.9,2.8),(50,1.2,1.2),(51,.8,.8)],
             (6,12,18,24,31,39,44),(13,23,31),18)
    b = Hull("breached",11,46,[(0,1.6,1.4),(2,3.4,3.3),(5,4.6,4.1),(11,4.8,4.35),
              (30,4.6,4.2),(36,3.8,3.5),(41,1.7,1.5),(43,.8,.8)],
             (5,9,12,17,22,26,30,36),(9,21,28),14)
    c = Hull("severed",13,64,[(0,1.6,1.5),(2,3.6,3.4),(6,4.8,4.65),(12,5.48,5.18),
              (30,5.48,5.18),(35,5.4,4.95),(46,5.2,4.85),(52,4.4,4.2),(58,2.4,2.1),(61,.9,.9)],
             (5,11,16,23,28,38,44,50,54),(13,25,44),19)
    for hull in (a,b,c):
        hull.skin()
        hull.bow()
        hull.stern()
        hull.sail()
        hull.trim()
        hull.bridge()
    a.stores(7,-1,"storage_1")
    a.stores(11,1,"storage_2")
    a.life(27,1)
    a.engine(37,-1)
    b.stores(7,-1,"storage_1")
    b.life(24,-1)
    b.engine(33,1)
    c.stores(8,1,"storage_1")
    c.stores(11,-1,"storage_2")
    c.stores(27,1,"storage_3")
    c.life(41,1)
    c.engine(49,-1)
    for hull in (a,b,c):
        hull.damage()
        yield hull
    for hull in (a,b,c):
        yield RolledHull(hull)


def export(check, neo):
    folders = [HERE.parents[1]/"src/main/resources/data/aquatic_expansion/structures/submarine_wreck"]
    if neo:
        folders.append(neo/"src/main/resources/data/aquatic_expansion/structure/submarine_wreck")
    results = []
    for h in designs():
        result = h.finish()
        results.append(result)
        raw = write_nbt(h,h.size)
        print(result["id"],h.size,result["solid"],result["fixtures"])
        for folder in folders:
            path = folder/(h.name+".nbt")
            if check:
                assert gzip.decompress(path.read_bytes()) == raw, path
            else:
                folder.mkdir(parents=True,exist_ok=True)
                path.write_bytes(gzip.compress(raw,mtime=0))
    catalog = HERE/"layout.json"
    doc = json.dumps(results,indent=2)+"\n"
    if check:
        assert catalog.read_text(encoding="utf8")==doc
    else:
        catalog.write_text(doc,encoding="utf8")


if __name__=="__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--neo", type=Path, help="also export/check the given NeoForge project root")
    parser.add_argument("--check",action="store_true")
    args = parser.parse_args()
    export(args.check,args.neo)
