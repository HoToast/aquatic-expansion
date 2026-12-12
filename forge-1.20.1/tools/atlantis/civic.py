from masonry import Plan, CUT, STONE, SMOOTH, WAVE, KEY, TRIDENT, BRICK, DARK, CUT_SLAB, RAW_SLAB, slab, stair, wall, paving


def road(name,cn,en,arms):
    straight=name=="straight"
    width,depth=(5,11) if straight else (9,9)
    p=Plan("infrastructure/roads/"+name,cn,en,0,width,depth,
           "五格宽石路；切制缘石齐平，接头由中点对齐。","一段缘石磨损，路面贯通。",margin=0)
    cx,cz=width//2,depth//2
    for z in range(depth):
        for x in range(width):
            dx,dz=x-cx,z-cz
            ns=abs(dx)<=2 and (abs(dz)<=2 or ("north" if dz<0 else "south") in arms)
            ew=abs(dz)<=2 and (abs(dx)<=2 or ("west" if dx<0 else "east") in arms)
            if not (ns or ew):continue
            edge=(abs(dx)==2 and not (ew and ("east" if dx>0 else "west") in arms)) or (
                abs(dz)==2 and not (ns and ("north" if dz>0 else "south") in arms))
            p.put(x,0,z,CUT if edge else STONE if (x+2*z)%7==0 else SMOOTH)
    p.put(cx-1,0,cz,STONE)
    for d in arms:
        x,z={"north":(cx,0),"south":(cx,depth-1),"west":(0,cz),"east":(width-1,cz)}[d]
        p.entry(d,x,0,z,5)
    p.mark("路心",cx,1,cz)
    return p


def plaza(large):
    n=23 if large else 13;c=n//2
    p=Plan("infrastructure/plazas/"+("agora" if large else "square"),
           "海市集会广场" if large else "街坊小广场","Maritime Agora" if large else "Neighbourhood Square",
           0,n,n,"四面开敞，中心铺纹与四边席台留下集会和摆摊空间。","边角石席缺损，拼花有素石补缺。",margin=0)
    paving(p,0,0,n-1,n-1);p.mosaic(3,3,n-4,n-4,0,color="cyan" if large else "yellow")
    for x,z in ((2,2),(n-3,2),(2,n-3),(n-3,n-3)):
        p.put(x,1,z,CUT);p.put(x,2,z,WAVE if large else slab())
        if large:
            p.put(x,3,z,wall());p.put(x,4,z,slab(CUT_SLAB))
    if large:
        for x in (3,16):
            for z in (2,20):
                p.line(x,z,"x",4,1,stair("north" if z==2 else "south"))
    p.put(c-2,0,c+1,STONE);p.put(2,2,n-3,slab(RAW_SLAB))
    for d,x,z in [("north",c,0),("south",c,n-1),("east",n-1,c),("west",0,c)]:
        p.entry(d,x,0,z,5)
    p.mark("广场中心",c,1,c)
    return p


def fragment():
    p=Plan("infrastructure/decorations/colonnade_fragment","断柱残垣","Broken Colonnade",0,9,7,
           "折角残墙、尚立的半柱与横倒的回纹柱头构成路边遗迹。","只剩基础与墙根。",margin=1)
    paving(p,0,0,8,6)
    for x,h in enumerate((3,3,4,3,2,1,1),start=1):
        p.box(x,5,x,5,1,h,STONE);p.put(x,h,5,KEY if x<4 else slab(RAW_SLAB))
    p.box(1,3,1,4,1,2,CUT);p.column(2,2,0,4,broken=True)
    p.column(7,2,0,2,broken=True);p.put(5,1,3,KEY);p.put(4,1,3,slab(RAW_SLAB))
    p.entry("north",4,0,0,3);p.mark("残垣前",4,1,2)
    return p


def rise():
    p=Plan("infrastructure/roads/terrace_steps","三级驳岸街梯","Quay Steps",0,5,9,
           "五格宽连续台阶连接两条标高相差三格的街道，两端各留平段。","东侧一枚缘石磨平。",
           margin=0,terrain="北低南高、相差三格的台地")
    for z in range(9):
        y=min(3,max(0,(z-1)//2))
        p.box(0,z,4,z,0,y,STONE)
        for x in range(5):
            p.put(x,y,z,stair("south") if z in (3,5,7) else CUT if x in (0,4) else SMOOTH)
    p.put(4,2,6,STONE)
    p.entry("north",2,0,0,5);p.entry("south",2,3,8,5);p.mark("上层平台",2,4,8)
    return p


def modules():
    return [road("straight","直街","Straight Street",["north","south"]),
            road("corner","街角","Street Corner",["north","east"]),
            road("tee","丁字街口","T Junction",["north","west","east"]),
            road("cross","十字街口","Crossroads",["north","south","west","east"]),
            plaza(False),plaza(True),fragment(),rise()]
