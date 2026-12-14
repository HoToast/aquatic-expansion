from masonry import (Plan, STONE, CUT, SMOOTH, KEY, WAVE, TRIDENT, BRICK, DARK, BLUE,
                     SAND, SAND_CUT, SAND_CUT_SLAB, SAND_STAIR, RED_CUT_SLAB,
                     CUT_SLAB, RAW_SLAB, slab, stair, wall, glazed, paving, bench)


def domus():
    p=Plan("medium/domus","列柱天井宅邸","Peristyle Domus",3,23,25,
           "街门、接客中庭和后部会客室贯成一线，蓄雨池四面设柱。卧室与宴饮室开向回廊。",
           "东北卧室露天，砂岩坡面在院角断开，赤色内檐还环绕着中庭。",margin=2)
    p.box(0,0,22,24,0,1,STONE);paving(p,0,0,22,24,1)
    p.room(1,2,21,23,1,6)
    p.arch(10,2,"x",3,1,3);p.arch(16,23,"x",3,1,3)
    for x in (6,16):
        p.box(x,3,x,22,2,5,STONE)
        for z in (5,12,19):
            p.arch(x,z-1,"z",3,1,3)
    for z in (8,16):
        for x in (2,17):
            p.box(x,z,x+3,z,2,5,STONE)
    for x in (3,17):
        p.window(x,2,"x",3,2,2)
    for x in (3,8,12):
        p.window(x,23,"x",2,2,2)
    for x in (1,21):
        for z in (4,10,18):
            p.window(x,z,"z",3,2,3)
    # Ring roof slopes into the compluvium, exposing the peristyle and pool.
    for z in range(1,25):
        for x in range(23):
            edge=max(7-x,x-15,7-z,z-17)
            if edge>=0:
                h=6+min(3,edge//2)
                if x in (1,21) or z in (2,23):
                    p.box(x,z,x,z,7,h-1,STONE)
                if edge in (2,4,6):
                    p.put(x,h-1,z,SAND)
                p.put(x,h,z,slab(RED_CUT_SLAB,True) if edge==0 else SAND_CUT if edge in (3,6) else SAND)
    for x,z in [(7,z) for z in (7,12,17)]+[(15,z) for z in (7,12,17)]+[(11,7),(11,17)]:
        p.column(x,z,1,6)
    p.basin(9,10,13,14,1)
    p.mosaic(8,18,14,22,1,color="blue")
    bench(p,2,4,"z",3,2,"west");bench(p,18,17,"z",4,2,"east")
    bench(p,9,22,"x",4,2,"south")
    p.vessel(2,2,7,"chest","east");p.vessel(20,2,5,pattern="shelter")
    p.vessel(3,2,20,"barrel","up");p.vessel(7,2,21,"flower_pot")
    p.breach(20,5,5,5,4);p.put(18,2,7,slab(RAW_SLAB))
    p.entry("north",11,1,0,3);p.entry("south",17,1,24,3)
    p.mark("中庭西廊",8,2,12);p.mark("会客室",11,2,20);p.mark("宴饮室",19,2,19)
    return p


def stoa():
    p=Plan("medium/stoa","滨市长柱廊","Market Stoa",3,29,11,
           "海浪纹楼板上增设二层敞廊，沿广场的长边有八个开敞柱间；第二排内柱与背墙之间依次为摊位、长凳和货柜。",
           "东端一跨整体敞开，内柱留下矮墩，连续回纹檐带在断端可见。")
    paving(p,0,0,28,10)
    p.box(0,3,28,10,1,1,CUT)
    p.line(0,2,"x",29,1,stair("south"))
    p.box(1,9,27,9,2,6,STONE)
    for x in (1,5,9,13,17,21,25,27):
        p.column(x,3,1,6 if x!=25 else 3,wide=x not in (1,27),broken=x==25)
    for x in (1,9,17,25):
        p.column(x,7,1,6 if x!=25 else 3,broken=x==25)
    p.rect(1,3,27,9,7,CUT)
    p.line(1,3,"x",27,7,WAVE)
    for x in (1,5,9,13,17,21,25,27):
        for z in (3,9):p.column(x,z,7,11,motif=KEY)
    for x in (1,9,17,25):p.line(x,3,"z",7,11,SMOOTH)
    p.line(1,9,"x",27,11,CUT)
    for x in range(29):
        for z in range(2,11):
            y=12+(z-2)//4
            if z>=6 and (x in (1,9,17,25) or z==9):p.box(x,z,x,z,12,y-1,CUT)
            if z==10:p.put(x,y-1,z,CUT)
            p.put(x,y,z,CUT if z in (2,10) else stair("south",SAND_STAIR) if z==6 else SAND_CUT if z==3 else SAND)
    p.line(1,3,"x",27,11,KEY);p.line(1,9,"x",27,6,KEY)
    for x in (3,8,13,18,23):
        p.window(x,9,"x",3,3,2)
        p.line(x,9,"x",3,6,KEY)
    for x in (2,10,18):
        bench(p,x,8,"x",4,2,"south")
    p.vessel(6,2,8,pattern="shelter");p.vessel(15,2,8,"barrel","up")
    p.breach(27,4,5.8,6.2,4)
    p.put(24,2,5,stair("east"));p.put(25,2,5,slab(RAW_SLAB))
    p.entry("north",15,0,0,3);p.entry("west",0,1,5,3);p.entry("east",28,1,5,3)
    p.mark("檐下步道",15,2,5);p.mark("摊位",14,2,7)
    return p


def bouleuterion():
    p=Plan("medium/bouleuterion","城邦议事厅","Bouleuterion",3,21,23,
           "北门进入发言席，两条侧通道绕至三面折回的阶梯议席。门廊上方的高窗层与残留屋架围合厅堂。",
           "南端屋顶大部脱落，西翼仍有遮蔽，席位和中央讲台保存。",margin=2)
    paving(p,0,0,20,22);p.room(1,4,19,21,0,7)
    p.arch(9,4,"x",3,0,4,key=TRIDENT)
    for x in (4,8,12,16):
        p.column(x,2,0,5)
    p.line(3,2,"x",15,6,KEY);p.gable(2,1,18,4,7,pitch=3,ridge=RED_CUT_SLAB)
    for y,material in ((8,WAVE),(12,KEY)):
        p.rim(1,4,19,21,y,material)
    for x in (1,19):
        for z in (4,7,11,15,18,21):p.box(x,z,x,z,9,11,CUT)
    for z in (4,21):
        for x in (4,8,12,16):p.column(x,z,8,11)
    p.gable(0,5,20,22,13,pitch=3)
    for x in (1,19):
        for z in (7,12,17):
            p.arched_window(x,z,"z",3,3,2)
    for x in (3,14):
        p.arched_window(x,4,"x",3,2,3)
    for x in (4,13):
        p.window(x,21,"x",4,4,2)
    p.breach(11,17,10,10,5)
    p.put(20,13,22,None)
    p.mosaic(7,7,13,11,0);p.rect(9,7,11,7,1,slab(CUT_SLAB))
    # Three square horseshoes of seats, with side stairs separating the benches.
    for i in range(4):
        z=13+2*i;xl=6-i;xr=14+i;y=i+1
        p.box(xl,z,xr,z+1,1,y,STONE)
        bench(p,xl,z,"x",xr-xl+1,y,"south")
        for x in (xl,xr):
            p.box(x,9,x,z,1,y,STONE)
            bench(p,x,9,"z",z-9,y,"west" if x==xl else "east")
        for x in (7,13):
            p.put(x,y,z,stair("south"));p.put(x,y,z+1,CUT)
    p.vessel(3,1,6,pattern="arms_up");p.vessel(17,1,6,"chest","west")
    p.entry("north",10,0,0,3);p.mark("发言区",10,1,10);p.mark("后排议席",10,5,20)
    return p


def lighthouse():
    p=Plan("medium/lighthouse","岬角灯塔","Pharos",3,13,13,
           "方形基座逐层收分，内梯绕着塔心通到四面透空的火盆平台。蓝带与海浪纹标示层高。",
           "上层栏杆和朝海的一角檐口折损，内梯连续。",margin=2,terrain="平整岩台或港湾岬角")
    paving(p,0,0,12,12)
    for y in range(1,19):
        inset=1 if y<=8 else (2 if y<=14 else 3)
        p.rim(inset,inset,12-inset,12-inset,y,WAVE if y in (7,14) else CUT if y in (1,8,15,18) else STONE)
        if y in (8,14):
            p.rim(inset+1,inset+1,11-inset,11-inset,y,SMOOTH)
            p.rim(inset-1,inset-1,13-inset,13-inset,y,slab(CUT_SLAB,True))
    p.arch(5,1,"x",3,0,4,key=WAVE)
    for x,z,axis,y in [(1,4,"z",3),(1,8,"z",3),(11,3,"z",3),(11,7,"z",3),
                       (3,11,"x",3),(7,11,"x",3),(10,5,"z",10),(2,5,"z",10),
                       (5,10,"x",10),(5,2,"x",10),(5,3,"x",15),(5,9,"x",15)]:
        p.window(x,z,axis,2,y,2)
    for x in (2,10):
        p.put(x,9,3,BLUE);p.put(x,9,9,BLUE)
    # Two walking cells per rise; the footprint repeats after sixteen cells, eight blocks higher.
    path=[(x,4) for x in range(4,8)]+[(8,z) for z in range(4,8)]+[(x,8) for x in range(8,4,-1)]+[(4,z) for z in range(8,4,-1)]
    path=path[2:]+path[:2]
    for i in range(36):
        x,z=path[i%16];nx,nz=path[(i+1)%16];y=1+i//2
        p.put(x,y-1,z,CUT)
        facing=next(k for k,(dx,dz) in {"east":(1,0),"west":(-1,0),"north":(0,-1),"south":(0,1)}.items() if (nx-x,nz-z)==(dx,dz))
        p.put(x,y,z,stair(facing) if i%2==0 else SMOOTH)
    p.box(6,6,6,6,1,18,SMOOTH)
    # Keep a headroom slot above the last four treads. Step directly from the last tread to the deck.
    p.rect(2,2,10,10,18,CUT)
    for i in range(28,36):
        x,z=path[i%16];nx,nz=path[(i+1)%16];y=1+i//2
        if y<18:p.put(x,18,z,None)
    p.rim(2,2,10,10,19,wall())
    for x,z in ((3,3),(9,3),(3,9),(9,9)):
        p.column(x,z,18,22,motif=WAVE)
    p.rim(3,3,9,9,23,KEY)
    for inset in range(3):
        p.rim(3+inset,3+inset,9-inset,9-inset,24+inset,SAND if inset!=2 else CUT)
        if inset:p.rim(3+inset,3+inset,9-inset,9-inset,23+inset,SAND_CUT)
    for x,z in ((4,6),(8,6),(6,4),(6,8)):
        p.put(x,25,z,BLUE)
    p.put(6,26,6,slab());p.put(6,19,6,DARK);p.put(6,20,6,slab(CUT_SLAB,True))
    p.breach(10,9,2.8,3.2,20)
    p.vessel(8,19,8,"chest","west")
    p.entry("north",6,0,0,3);p.mark("内梯起点",6,1,3);p.mark("灯室平台",7,19,7)
    return p


def thermae():
    p=Plan("medium/thermae","三池公共浴场","Harbour Thermae",4,25,29,
           "更衣前厅的分格拱窗照入门廊；长边的三联浴场窗面向双池、大冷水池与半圆后厅。",
           "大池上方的桶形拱顶只剩数道拱肋；西廊一段矮墙崩落。",margin=2)
    p.box(0,0,24,28,0,1,STONE);paving(p,0,0,24,28,1)
    p.room(1,2,23,24,1,6)
    p.arch(10,2,"x",5,1,4,key=WAVE)
    p.box(2,7,22,7,2,6,STONE);p.arch(10,7,"x",5,1,4,key=WAVE)
    for x0,x1 in ((3,8),(16,21)):
        p.basin(x0,9,x1,14,1)
    p.basin(5,17,19,22,1)
    for x in (3,21):
        bench(p,x,3,"z",3,2,"west" if x==3 else "east")
    p.mosaic(9,8,15,15,1)
    for z in (8,15,21):
        for x in (3,21):
            p.column(x,z,1,6,motif=WAVE)
    for x in (1,23):
        for z in (5,12,19):
            p.arched_window(x,z-2,"z",5,2,2,mullion=True)
            p.put(x,6,z,WAVE)
        for z in (3,9,16,23):
            p.box(0 if x==1 else 24,z,0 if x==1 else 24,z,2,5,CUT)
    for x in (3,17):
        p.arched_window(x,2,"x",5,2,2,mullion=True)
        p.window(x,24,"x",4,2,2)
    # Transverse masonry ribs: vertical haunch, stepped arch, flat keystone at the crown.
    for z in (8,15,22):
        for x in range(2,23):
            run=min(x-2,22-x);y=6+min(5,run)
            p.put(x,y,z,CUT if run<9 else WAVE)
            if 0<run<6:p.put(x,y-1,z,stair("east" if x<12 else "west",top=True))
    p.gable(0,1,24,7,7,pitch=4,ridge=SAND_CUT_SLAB)
    for x in range(2,7):
        for z in range(8,23):
            p.put(x,6+x-2,z,SAND_CUT if z in (8,15,22) or x==2 else stair("east",SAND_STAIR))
    p.breach(2,17,3,4,4)
    p.put(1,4,14,None)  # The west fracture takes the last detached window springer with it.
    p.arch(10,24,"x",5,1,4,key=WAVE)
    for x,z in [(7,24),(7,25),(8,26),(9,27),(10,27),(11,28),(12,28),(13,28),(14,27),(15,27),(16,26),(17,25),(17,24)]:
        p.box(x,z,x,z,2,4,SMOOTH);p.put(x,5,z,WAVE)
    p.window(11,28,"x",3,2,2)
    for y in (3,4):
        p.put(12,y,28,wall())
    p.rect(10,25,14,26,1,glazed("cyan",0,0))
    p.vessel(4,2,4,"barrel","up");p.vessel(20,2,4,pattern="angler")
    p.entry("north",12,1,0,5);p.mark("前厅",12,2,5);p.mark("两池之间",12,2,12);p.mark("后浴室",12,2,25)
    return p
