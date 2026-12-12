from masonry import (Plan, MOD, STONE, CUT, SMOOTH, TRIDENT, WAVE, KEY, CUT_SLAB, RAW_SLAB,
                     BRICK, DARK, BLUE, CLAY, WATER, SAND, SAND_CUT, SAND_STAIR, SAND_CUT_SLAB,
                     RED_CUT, RED_CUT_SLAB, state, slab, stair, wall, paving, bench)


def house_01():
    p=Plan("small/house_01","前廊灶间民居","Porch House",1,9,11,
           "北侧双柱门廊通往长屋。红砂岩压脊伸过门廊，灶间后方以石墩分隔双窗。","西北屋面脱落，廊柱仍承托门楣。")
    paving(p,0,0,8,10)
    p.room(1,3,7,9,0,4)
    p.arch(3,3,"x",3,0,3)
    for x in (1,7):
        p.column(x,1,0,3)
    p.line(1,1,"x",7,4,CUT)
    for x in (1,7):
        p.window(x,5,"z",3,1,2)
    for x in (2,5):
        p.window(x,9,"x",2,1,2)
    p.gable(0,1,8,10,5,ridge=RED_CUT_SLAB)
    p.breach(0,2,3,3,4)
    p.rect(2,7,3,7,1,CUT)
    bench(p,5,7,"z",2,1,"east")
    p.put(2,1,8,CLAY)
    p.vessel(2,2,8,"flower_pot")
    p.vessel(3,1,8,"barrel","up")
    p.vessel(6,1,4)
    p.put(1,1,2,slab(RAW_SLAB))
    p.entry("north",4,0,0,3); p.mark("灶间",4,1,8)
    return p


def house_02():
    p=Plan("small/house_02","弯院陶工宅","Potter’s Court",1,11,13,
           "东侧院门转入制陶间与卧室。两道浅砂岩单坡屋顶向院内排水，内檐嵌一条赤色缘石。","院角半塌，留下一段断檐和门框。")
    paving(p,0,0,10,12)
    p.room(0,1,9,5,0,4); p.room(0,5,4,11,0,4)
    p.arch(2,5,"x",1,0,3)
    p.arch(6,5,"x",3,0,3)
    p.window(0,7,"z",2,1,2)
    for x in (2,6):
        p.window(x,1,"x",2,1,2)
    p.window(4,7,"z",3,1,2)
    p.window(9,2,"z",2,1,2)
    for x in range(0,10):
        for z in range(0,6):
            if x in (0,9) or z==1:
                p.box(x,z,x,z,5,4+(5-z)//2,STONE)
            surface=stair("north",SAND_STAIR) if z in (1,3) else SAND
            p.put(x,5+(5-z)//2,z,surface if z<5 else slab(RED_CUT_SLAB,True))
    for x in range(5):
        for z in range(5,12):
            if z in (5,11):
                p.box(x,z,x,z,5,4+(4-x)//2,STONE)
            p.put(x,5+(4-x)//2,z,RED_CUT if x==4 else SAND_CUT)
    p.line(4,12,"x",7,1,wall())
    p.line(10,6,"z",2,1,wall())
    p.line(10,11,"z",2,1,wall())
    p.rect(5,10,8,10,1,slab(CUT_SLAB,True))
    p.vessel(6,2,10,pattern="shelter");p.vessel(8,2,10,"flower_pot")
    p.vessel(2,1,10,"chest","east");p.vessel(8,1,2,"barrel","up")
    p.breach(2,11,3.2,3.3,2)
    p.put(4,1,11,slab(RAW_SLAB))
    p.entry("east",10,0,9,3);p.mark("露天制陶台",7,1,9);p.mark("西翼卧室",2,1,8)
    return p


def house_03():
    p=Plan("small/house_03","双台露台屋","Terrace House",1,11,11,
           "南入口通向底层起居室，西侧的室外梯另通平顶露台，女儿墙环抱晾晒区。","东侧露台连同墙顶坍落，南侧踏步尚存。")
    paving(p,0,0,10,10)
    p.room(3,1,9,8,0,4)
    p.arch(5,8,"x",3,0,3)
    p.window(9,3,"z",3,1,2)
    p.window(5,1,"x",3,1,2)
    p.window(3,5,"z",2,1,2)
    p.rect(3,1,9,8,4,SMOOTH)
    p.rim(3,1,9,8,5,slab(CUT_SLAB))
    for i in range(4):
        p.box(1,7-i,2,7-i,1,i,STONE)
        p.rect(1,7-i,2,7-i,i+1,stair("north"))
    p.rect(1,2,3,3,4,CUT)
    p.put(3,5,3,None)
    for x in (4,6,8):
        p.put(x,5,1,CLAY)
    p.vessel(4,5,2,pattern="heart")
    bench(p,4,2,"z",3,1,"west")
    p.vessel(8,1,2,"chest","south")
    p.breach(9,6,2.7,3.2,2)
    p.put(10,1,6,slab());p.put(9,1,7,CUT)
    p.entry("south",6,0,10,3);p.entry("west",0,0,8,1)
    p.mark("起居间",6,1,4);p.mark("晾晒台",5,5,4)
    return p


def shop():
    p=Plan("small/shop","沿街鱼货铺","Taberna",1,9,11,
           "临街大开间，L 形石柜台留有东侧进出缺口。后店有器皿与存货。","街廊东端顶棚和侧墙脱落。")
    paving(p,0,0,8,10)
    p.room(0,3,8,10,0,4)
    p.box(1,3,7,3,1,4,None)
    for x in (0,8):
        p.column(x,1,0,3)
    p.line(0,1,"x",9,4,KEY)
    p.rect(1,3,4,3,1,slab(CUT_SLAB,True));p.put(1,1,4,stair("west"))
    p.vessel(2,2,3,"flower_pot")
    p.line(1,7,"x",3,1,SMOOTH);p.vessel(2,2,7,pattern="angler")
    p.vessel(7,1,9,"barrel","up");p.vessel(5,1,9,"chest")
    for z in range(1,11):
        h=5+(z-1)//4
        for x in (0,8):
            p.box(x,z,x,z,5,h-1,STONE)
        surface=slab(SAND_CUT_SLAB,True) if z==1 else SAND
        if z in (5,9):surface=stair("south",SAND_STAIR)
        if z==10:surface=SAND_CUT
        p.line(0,z,"x",9,h,surface)
    p.window(0,5,"z",3,1,2);p.window(8,6,"z",3,1,2)
    for x in (1,5):
        p.window(x,10,"x",3,1,2)
    p.breach(8,2,3.4,3.5,3)
    p.put(8,1,2,slab(RAW_SLAB))
    p.entry("north",4,0,0,7);p.mark("柜台后",6,1,5)
    return p


def shrine():
    p=Plan("small/shrine","潮汐壁龛","Tidal Shrine",1,9,9,
           "露天奉献庭以折弧神龛收束视线；两侧短翼留置供器。","左侧神龛上檐损毁，柱础和祭坛保存。")
    paving(p,0,0,8,8)
    for x,z,h in [(1,4,3),(1,5,3),(2,6,4),(3,7,5),(4,7,6),(5,7,5),(6,6,4),(7,5,3),(7,4,3)]:
        p.box(x,z,x,z,1,h,SMOOTH)
        p.put(x,h,z,slab(CUT_SLAB))
        p.put(x,2,z,WAVE)
    p.rect(3,6,5,6,1,BRICK);p.put(4,2,6,TRIDENT);p.put(4,3,6,slab())
    for y in (3,4,5):
        p.put(4,y,7,TRIDENT)
    for x in (1,7):
        p.column(x,2,0,3,motif=TRIDENT,broken=x==1)
        p.line(x,3,"z",2,1,slab())
    p.put(3,1,5,BLUE);p.vessel(3,2,5,pattern="arms_up")
    p.put(2,1,4,slab(RAW_SLAB))
    p.vessel(6,1,5,"chest","north")
    p.entry("north",4,0,0,5);p.mark("奉献庭",4,1,4)
    return p


def warehouse():
    p=Plan("small/warehouse","双廒港仓","Harbour Magazine",2,15,19,
           "卸货门正对通长搬运道。两侧分仓的短隔墙、货台和器皿按货种分组。","后廒屋架连同西侧墙段坍塌，装卸面仍完整。")
    paving(p,0,0,14,18);p.room(1,2,13,17,0,5)
    p.arch(5,2,"x",5,0,4,trim=CUT,key=WAVE)
    p.arch(6,17,"x",3,0,3)
    for z in (6,11,15):
        p.rect(2,z,4,z,1,STONE);p.rect(10,z,12,z,1,STONE)
        for x in (1,13):
            p.window(x,z-2,"z",3,2,2)
    for x in (2,10):
        p.window(x,17,"x",3,2,2)
        p.window(x,2,"x",2,2,2)
    p.gable(0,2,14,18,6,pitch=3,color=SAND_CUT,eave_trim=RED_CUT_SLAB,ridge=RED_CUT_SLAB)
    for z in (5,10):
        p.line(2,z,"x",11,5,CUT)
    p.breach(2,15,5.6,5.3,3)
    p.put(6,3,17,None)
    for x,z in [(2,4),(3,4),(2,9),(3,9),(11,4),(12,4),(12,13)]:
        p.vessel(x,1,z,"barrel","south")
    p.vessel(2,2,4,"barrel","up");p.vessel(11,1,9,"chest","west")
    p.vessel(3,1,13,pattern="shelter");p.vessel(4,1,14)
    p.put(2,1,16,stair("west",MOD+"white_sandstone_stairs"));p.put(3,1,16,slab(RAW_SLAB))
    p.entry("north",7,0,0,5);p.entry("south",7,0,18,3);p.mark("搬运道",7,1,13)
    return p


def fountain():
    p=Plan("small/fountain_court","双盏喷泉庭","Fountain Court",2,13,13,
           "四方入口通往环形步道；八角池与叠置石盏使喷泉在海水中仍有轮廓。","西南池沿与外栏有两处豁口。")
    paving(p,0,0,12,12)
    for x in range(13):
        for z in range(13):
            dx,dz=abs(x-6),abs(z-6)
            if max(dx,dz)==6 and min(dx,dz)>1:
                p.put(x,1,z,wall() if (x+z)%3 else CUT)
            if max(dx,dz)<=3 and dx+dz<=5:
                rim=max(dx,dz)==3 or dx+dz==5
                p.put(x,0,z,BRICK);p.put(x,1,z,WAVE if rim else state(WATER,level=0))
    p.put(6,1,6,TRIDENT);p.put(6,2,6,SMOOTH)
    for x,z in [(6,6),(5,6),(7,6),(6,5),(6,7)]:
        p.put(x,3,z,slab(CUT_SLAB,True))
    p.put(6,4,6,wall());p.put(6,5,6,slab())
    p.put(3,1,8,stair("west"));p.put(1,1,12,None);p.put(2,1,11,slab(RAW_SLAB))
    for d,x,z in [("north",6,0),("south",6,12),("east",12,6),("west",0,6)]:
        p.entry(d,x,0,z,3)
    p.mark("环池步道",6,1,2)
    return p
