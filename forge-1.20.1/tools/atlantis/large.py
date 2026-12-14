from math import atan2, hypot, pi
from masonry import (Plan, STONE, SMOOTH, CUT, KEY, WAVE, TRIDENT, BRICK, DARK, CLAY, BLUE,
                     SAND, SAND_CUT, SAND_SLAB, SAND_CUT_SLAB, SAND_STAIR, RED_CUT_SLAB,
                     CUT_SLAB, RAW_SLAB, slab, stair, glazed, wall, portal_steps,
                     paving, bench, outward)


def library():
    p=Plan("large/library","潮历图书馆","Library of the Tides",5,27,31,
           "阅览中厅从两层券窗和记录席背后的长窗采光。档案壁龛穿插在窗间，东南直梯通向二层回廊。",
           "西南上廊及部分屋顶坍毁，碎石落在封闭书龛旁；前立面保留交替山花。",margin=2)
    paving(p,0,0,26,30)
    p.box(1,4,25,29,1,2,STONE);paving(p,1,4,25,29,2);portal_steps(p,13,2,21,2)
    p.room(2,6,24,28,2,12)
    for x in (5,12,19):
        p.arch(x,6,"x",3,2,4,trim=CUT,key=KEY)
        p.arch(x,6,"x",3,9,3,trim=CUT,key=TRIDENT)
    # Paired shields, two orders of columns and alternating aediculae on the upper facade.
    for x in (3,9,11,16,18,23):
        p.column(x,4,2,7)
        p.column(x,5,8,12,motif=TRIDENT)
    p.rect(2,4,24,6,8,CUT);p.line(2,4,"x",23,8,KEY)
    p.rect(2,5,24,6,13,CUT)
    for cx in (6,13,20):
        for dx in range(-2,3):
            top=14+(2-abs(dx))//(1 if cx==13 else 2)
            p.box(cx+dx,5,cx+dx,5,14,top-1,SMOOTH)
            p.put(cx+dx,top,5,slab(CUT_SLAB))
            p.put(cx+dx,14,6,SMOOTH)
    for x in (3,21):
        p.rect(x,7,x+2,27,8,SMOOTH)
    p.rect(3,7,23,9,8,SMOOTH);p.rect(3,25,23,27,8,SMOOTH)
    for z in (10,15,20,25):
        for x in (3,22):
            p.box(x,z,x+1,z,3,7,CUT)
            p.box(x,z,x+1,z,9,12,CUT)
    for z in range(10,25):
        if z%5==0:continue
        for x in (3,23):
            for y in (4,6,10,12):
                p.put(x,y,z,slab(CUT_SLAB,True))
    for x in (2,24):
        inner=3 if x==2 else 23
        for z in (11,16,21):
            p.arched_window(x,z,"z",3,9,2)
            p.window(x,z,"z",3,4,2)
            # Keep the stacks in the next bay and below the sills, clear the sightline into the hall.
            for zz in range(z,z+3):
                for y in (6,10,12):
                    p.put(inner,y,zz,None)
    for x in (5,12,19):
        p.arched_window(x,28,"x",3,4,2)
        p.arched_window(x,28,"x",3,9,2)
    p.mosaic(7,10,19,23,2,color="yellow")
    for x in (8,16):
        for z in (13,19):
            p.rect(x,z,x+2,z,3,slab(CUT_SLAB,True))
            bench(p,x,z+2,"x",3,3,"south")
    for i in range(6):
        z=18+i
        p.box(19,z,20,z,3,2+i,STONE);p.rect(19,z,20,z,3+i,stair("south"))
    p.rect(19,24,21,25,8,SMOOTH)
    p.rect(8,27,17,27,3,slab(CUT_SLAB,True))
    p.vessel(10,4,27,"flower_pot");p.vessel(13,4,27,pattern="explorer")
    p.vessel(4,3,26,"chest","east");p.vessel(22,9,26,"chest","west")
    # Surviving roofs cover the stacks and a rear strip, leaving the reading hall legible.
    for x in range(1,26):
        for z in range(7,30):
            if x<7 or x>19 or z>24:
                height=13+min(x-1,25-x,3)//2
                material=stair("east" if x<13 else "west",SAND_STAIR) if x in (3,23) else SAND
                p.put(x,height,z,SAND_CUT if z in (9,15,25) else material)
    p.breach(3,24,4.9,6.5,7)
    p.put(4,3,23,stair("north"));p.put(5,3,24,slab(RAW_SLAB))
    p.entry("north",13,0,0,9);p.mark("阅览中厅",13,3,15);p.mark("东侧楼梯前",19,3,17)
    p.mark("二层回廊",20,9,25)
    return p


def temple():
    p=Plan("large/temple","海神六柱大神殿","Temple of the Sea God",6,31,41,
           "三重台基上设六柱门面与环柱廊，外廊、前室、祭坛和两间侧库层层递进。二重柱列与采光高窗围绕主殿尽端的三叉戟壁画。",
           "西南列柱和屋面缺失一跨，主山墙与东侧斜屋面保留。",margin=3)
    paving(p,0,0,30,40)
    for level in (1,2,3):
        p.rect(level,level+1,30-level,40-level,level,SMOOTH if level==3 else CUT)
    portal_steps(p,15,1,23,3)
    for z in (6,35):
        for x in (5,9,13,17,21,25):
            p.column(x,z,3,11,motif=TRIDENT,wide=True)
    for x in (5,25):
        for z in (10,15,20,25,30):
            broken=x==5 and z in (25,30)
            p.column(x,z,3,5 if broken else 11,motif=KEY,wide=True,broken=broken)
    for y,mat in ((12,CUT),(13,KEY),(14,slab(CUT_SLAB,True))):
        p.rim(5,6,25,35,y,mat)
    for x in range(5,26,2):
        p.put(x,13,6,TRIDENT)
    p.room(8,11,22,32,3,10)
    p.arch(13,11,"x",5,3,5,key=TRIDENT)
    for x in (8,22):
        for z in (14,19,24,29):
            p.window(x,z,"z",2,5,4)
    for x in (9,20):
        p.window(x,32,"x",2,6,3)
    for x in (11,19):
        p.column(x,15,3,9,motif=TRIDENT)
    p.mosaic(10,17,20,25,3,color="blue")
    p.rect(11,26,19,30,4,CUT);p.rect(13,27,17,30,5,BRICK)
    p.rect(14,28,16,29,6,TRIDENT);p.put(15,7,29,slab(CUT_SLAB,True))
    # Large trident readable even from the street: three prongs on a blue ground.
    p.box(11,31,19,31,5,10,BLUE)
    for dx in (-3,0,3):
        p.box(15+dx,31,15+dx,31,8,10,TRIDENT)
    p.line(12,31,"x",7,7,TRIDENT)
    p.box(15,31,15,31,5,8,TRIDENT)
    for x in (9,20):
        p.box(x,25,x+1,25,4,6,CUT);p.vessel(x,4,30,"chest")
    # Outer and inner orders share an open ambulatory above the altar.
    for y,mat in ((11,CUT),(12,WAVE),(21,KEY),(22,CUT)):
        p.rim(8,11,22,32,y,mat)
    for x in (8,22):
        for z in (11,15,19,23,27,32):p.column(x,z,12,20,wide=True)
    for z in (11,32):
        for x in (11,15,19):p.column(x,z,12,20,motif=TRIDENT)
    for x in (5,25):
        p.rect(x-1,6,x+1,35,14,SMOOTH)
        for z in (10,15,20,25,30):p.column(x,z,14,21,motif=WAVE)
    for z in (6,35):
        p.rect(5,z-1,25,z+1,14,CUT)
        for x in (5,9,13,17,21,25):p.column(x,z,14,21,motif=TRIDENT,wide=True)
    for y,mat in ((22,BRICK),(23,KEY)):p.rim(5,6,25,35,y,mat)
    for z in (10,15,20,25,30):
        p.line(5,z,"x",4,22,CUT);p.line(22,z,"x",4,22,CUT)
    p.gable(3,5,27,36,24,pitch=2,eave_trim=SAND_CUT_SLAB,ridge=SAND_SLAB)
    for dx in range(-8,9):
        p.put(15+dx,25,5,TRIDENT if dx%4==0 else KEY)
    for x in (5,25):p.put(x,25,5,slab(CUT_SLAB))
    p.put(15,31,5,TRIDENT);p.put(15,32,5,slab())
    p.breach(6,26,9.5,11,9);p.breach(19,25,4.4,8,13)
    p.put(6,4,24,stair("west"));p.put(7,4,25,KEY);p.put(6,4,26,slab(RAW_SLAB))
    p.vessel(20,4,27,"chest","north")
    p.entry("north",15,0,0,15);p.mark("东回廊",24,4,18);p.mark("主殿",15,4,20);p.mark("祭坛前",15,4,25)
    return p


def theatre():
    p=Plan("large/theatre","七弧露天剧场","Theatre of Seven Tiers",6,39,35,
           "七道弧形石席拥抱圆形乐池。两翼观众通道与后台分开，三扇布景门通向演员更衣区。",
           "西席上沿崩落两段，舞台右端柱头佚失。",margin=2,terrain="平整或南高北低的缓坡")
    cx,cz=19,14
    for z in range(35):
        for x in range(39):
            dx,dz=x-cx,z-cz;r=hypot(dx,dz)
            if z<=11 and 1<=x<=37 or r<=19.7 and z>=10 or 12<=z<=15:
                p.put(x,0,z,CUT if 18.6<r<19.8 else SMOOTH)
            if z>=15 and 6.5<=r<=19.7:
                tier=min(6,int((r-6.5)//2));h=tier+1
                if x<8 and z>22 and r>17.3: h-=2
                p.box(x,z,x,z,1,h,STONE)
                aisle=abs(dx)<1 or abs(abs(dx)-dz)<1.1
                edge=(r-6.5)%2<1
                cap=stair(outward(dx,dz)) if edge else CUT if aisle else SMOOTH
                p.put(x,h,z,cap)
                if r>18.9 and not aisle and (x>9 or z<21):
                    p.put(x,h+1,z,slab(CUT_SLAB))
            if r<6.5 and z>=10:
                if 5.1<r<6.3 or abs(dx)+abs(dz)==3:p.put(x,0,z,BRICK if r>5 else glazed("light_blue",x,z))
    p.box(3,1,35,9,1,1,CUT);p.room(4,2,34,7,1,5)
    for x in (7,18,29):
        p.arch(x,7,"x",3,1,3,key=WAVE)
    p.arch(18,2,"x",3,1,3)
    for x in (6,12,23,29):
        p.window(x,2,"x",3,2,2)
    for x in (4,34):
        p.window(x,4,"z",2,2,2)
    for x in (5,11,15,23,27,33):
        p.column(x,8,1,6 if x!=33 else 3,motif=WAVE,broken=x==33)
    p.line(4,8,"x",25,7,KEY)
    for x in (7,17,27):
        p.rect(x,10,x+4,10,1,stair("north"))
    p.rect(4,2,11,6,6,SAND);p.rect(26,2,34,5,6,SAND_CUT)
    p.line(4,6,"x",8,6,slab(RED_CUT_SLAB,True));p.line(26,5,"x",9,6,slab(RED_CUT_SLAB,True))
    p.vessel(5,2,3,"barrel","up");p.vessel(33,2,3,pattern="arms_up")
    p.entry("west",0,0,13,3);p.entry("east",38,0,13,3);p.entry("north",19,0,0,3)
    p.mark("乐池",19,1,14);p.mark("后台",19,2,4);p.mark("上层看台",19,8,33)
    return p


def amphitheatre():
    p=Plan("large/amphitheatre","三层拱廊竞技场","Elliptic Amphitheatre",8,43,49,
           "椭圆场芯外叠六层环席，顶层设临场观礼回廊。四条轴向券洞从外街穿入场芯，转角处由下层拱廊进入斜向席梯。",
           "西南段上层券墙与后排石席一同坍落，下层拱廊仍可环行。",margin=3)
    cx,cz=21,24
    for z in range(49):
        for x in range(43):
            dx,dz=x-cx,z-cz;v=dz*21/24;r=hypot(dx,v)
            if r>21.35:continue
            theta=atan2(v,dx);sector=(theta*24/(2*pi))%1
            near_pier=abs(sector-.5)*2
            damaged=dx<-5 and dz>5 and 1.85<theta<2.72
            p.put(x,0,z,CUT if 7.4<r<8.5 or r>19.6 else (CLAY if r<7.4 else SMOOTH))
            if 8.5<=r<17.9:
                ring=min(5,int((r-8.5)//1.55));h=ring+1
                if damaged and ring>=4:h-=2
                p.box(x,z,x,z,1,h,STONE)
                aisle=abs(abs(dx)-abs(v))<1.0
                p.put(x,h,z,stair(outward(dx,v)) if (r-8.5)%1.55<.8 else (CUT if aisle else SMOOTH))
            if 17.9<=r<=20.75 and not damaged:
                p.put(x,7,z,SMOOTH)  # upper promenade over the ambulatory
            if 20.05<=r<=21.35:
                for y in range(1,10):
                    if damaged and y>=5:continue
                    a=(y-1)%4
                    if a==3 or near_pier > (.62 if a<2 else .42):
                        p.put(x,y,z,KEY if y in (4,8) else CUT if a in (0,2) else STONE)
                if min(abs(dx),abs(dz))<=1:p.put(x,4,z,TRIDENT)
            # A cantilevered spectator walk, open to the bowl. The upper arcade
            # loses its crown first on either side of the collapsed seating.
            if r>=17.9 and not damaged:
                p.put(x,12,z,KEY if r<18.9 else SMOOTH)
                if r>=20.05:
                    worn=1.48<theta<2.99
                    for y in range(10,13):
                        if y==12 or near_pier>(.62 if y==10 else .42):
                            p.put(x,y,z,WAVE if y==12 else CUT)
                    for y in range(13,18):
                        if worn and y>13+(x+2*z)%3:break
                        if y==17 or near_pier>(.66 if y<16 else .38):
                            p.put(x,y,z,KEY if y==17 else BRICK if y==13 else CUT)
                    if not worn and near_pier>.5:p.put(x,18,z,slab(CUT_SLAB))
            # Barrel-vaulted vomitoria pass beneath the middle rows; outer arches are open too.
            lateral=min(abs(dx),abs(dz))
            if lateral<=1 and r>7:
                for y in range(1,4 if lateral==0 else 3):
                    p.put(x,y,z,None)
                if 11<r<18.2 and lateral!=0:
                    p.put(x,3,z,slab(CUT_SLAB,True))
            # Four stair cuts link the ambulatory to the seating rather than trapping it behind the terraces.
            if abs(abs(dx)-abs(v))<1.55 and 15.2<r<18.6:
                h=max(1,int((18.6-r)*1.45)+1)
                p.box(x,z,x,z,h+1,7,None);p.box(x,z,x,z,1,h,STONE)
                p.put(x,h,z,stair(outward(-dx,-v)))
    for x,z in ((5,37),(9,40),(7,35)):
        if (x,0,z) in p.cells:p.put(x,1,z,slab(RAW_SLAB))
    p.vessel(20,1,6,"chest","east")
    p.vessel(22,1,40,"chest","west")
    p.vessel(39,1,27,"chest","north")
    for direction,x,z in [("north",cx,0),("south",cx,48),("west",0,cz),("east",42,cz)]:
        p.entry(direction,x,0,z,3)
    p.mark("竞技场芯",cx,1,cz);p.mark("环廊",40,1,24);p.mark("东侧看台",35,5,29)
    return p


def palace():
    p=Plan("large/palace","双庭海王宫","Palace of the Two Courts",8,39,45,
           "由三门仪仗廊进入前朝广庭；第二道门楼连接带二层观礼台的四柱接见厅与高台王座。侧殿、档案室和两座内庭绕主轴连通。",
           "东南侧殿失顶，观礼廊有一处落柱；王座厅后墙和主要仪仗轴线保存。",margin=3)
    paving(p,0,0,38,44)
    p.box(1,3,37,43,1,1,STONE);paving(p,1,3,37,43,1);portal_steps(p,19,2,17,1)
    p.room(2,4,36,42,1,6)
    for x in (10,17,24):
        p.arch(x,4,"x",5,1,4,key=TRIDENT)
    for x in (4,32):
        p.arched_window(x,4,"x",3,2,2)
    for x in (2,36):
        for z in (8,14,25,34):
            p.arched_window(x,z,"z",5,2,2,mullion=True)
    for x in (8,15,23,30):
        p.column(x,3,1,6,motif=TRIDENT,wide=True)
    p.rect(7,3,31,5,7,CUT);p.line(7,3,"x",25,7,KEY)
    p.gable(7,3,31,6,8,pitch=4,ridge=SAND_SLAB)
    for x in (8,30):
        for z in (9,14,19):
            p.column(x,z,1,6,motif=KEY)
        p.box(x,7,x,21,7,7,KEY)
    p.mosaic(12,9,26,19,1,color="blue")
    for x in (4,32):
        p.rect(x,10,x+2,17,2,BRICK)
        for z in (11,15):p.vessel(x+1,3,z,pattern="shelter")
    p.box(3,21,35,21,2,8,STONE)
    for x,w in ((4,3),(16,7),(32,3)):
        p.arch(x,21,"x",w,1,4,key=TRIDENT)
    for x in (9,25):
        p.arched_window(x,21,"x",5,3,3,mullion=True)
    for z in (24,33):
        for x in (3,28):
            p.room(x,z,x+7,z+7,1,6)
            p.arch(x+3,z,"x",3,1,3)
            p.arch(x+3,z+7,"x",3,1,3)
            for wx in (x,x+7):
                p.window(wx,z+2,"z",3,2,3)
            if z==24:
                # Two open inner courts have coloured paving and low stone furnishings.
                p.mosaic(x+1,z+1,x+6,z+6,1,color="yellow")
                bench(p,x+1,z+2,"z",3,2,"west")
            else:
                p.gable(x,z,x+7,z+7,7,ridge=RED_CUT_SLAB)
                p.vessel(x+2,2,z+5,"chest","east")
                p.vessel(x+5,2,z+4,pattern="explorer")
    p.room(12,24,26,41,1,9)
    p.arch(16,24,"x",7,1,5,key=TRIDENT)
    for x in (12,26):
        for z in (27,35):
            p.arch(x,z,"z",3,1,4,key=WAVE)
        for z in (26,31,36):
            p.window(x,z,"z",3,6,2)
    for x in (14,22):
        p.arched_window(x,41,"x",3,5,2)
        p.window(x,42,"x",3,2,3)
    for x in (15,23):
        for z in (27,33):p.column(x,z,1,8,motif=TRIDENT,wide=True)
    p.mosaic(17,27,21,34,1,color="cyan")
    for i in range(3):
        p.rect(14+i,35+i,24-i,40,2+i,SMOOTH)
        p.rect(17,35+i,21,35+i,2+i,stair("south"))
    p.rect(17,39,21,40,5,DARK);p.put(19,6,39,stair("south"))
    p.box(18,40,20,40,6,8,TRIDENT);p.put(19,9,40,slab(CUT_SLAB))
    for x in (16,22):
        p.put(x,5,39,KEY);p.vessel(x,6,39,pattern="prize")
    # Side balconies sit directly on the four audience hall columns.
    for x in (15,23):
        for z in (27,33):p.put(x,9,z,KEY)
    for x in (12,23):
        p.rect(x,24,x+3,39,10,SMOOTH)
    for z in (24,39):p.rect(12,z,26,z+2,10,CUT)
    for x in (12,26):
        for z in (24,28,32,36,41):p.column(x,z,10,15,motif=WAVE)
        p.line(x,24,"z",18,16,KEY)
    for z in (24,41):
        for x in (15,19,23):p.column(x,z,10,15,motif=TRIDENT,wide=True)
        p.line(12,z,"x",15,16,BRICK)
    for x in (15,23):p.line(x,27,"z",11,11,wall())
    p.gable(11,23,27,42,17,pitch=3,color=SAND_CUT,ridge=SAND_SLAB)
    p.breach(24,32,6,7,8);p.breach(33,38,5,6,3)
    p.put(31,2,36,stair("east"));p.put(31,2,37,slab(RAW_SLAB))
    p.arch(5,42,"x",3,1,3,key=WAVE)
    p.vessel(6,2,27,"chest","east")
    p.vessel(21,6,40,"chest","north")
    p.entry("north",19,0,0,9);p.entry("south",6,0,44,3)
    p.mark("前朝广庭",19,2,14);p.mark("东内庭",32,2,27);p.mark("接见厅",19,2,30);p.mark("王座台",19,5,38)
    return p
