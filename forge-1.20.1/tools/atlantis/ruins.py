"""Street fragments. Local north is the open side of the original public walk."""
from masonry import (Plan, CUT, STONE, SMOOTH, WAVE, TRIDENT, KEY, BRICK,
                     RAW_SLAB, CUT_SLAB, SAND_CUT_SLAB, slab, stair, paving)


def plot(key, cn, en, width, depth, story, damage):
    p=Plan("infrastructure/decorations/"+key,cn,en,0,width,depth,story,damage,
           margin=2,terrain="局部海床台地")
    # Broken perimeter of a pavement, not a rectangular raft.
    paving(p,1,0,width-2,depth-2)
    p.line(1,1,"x",width-2,0,BRICK)
    for x in range(2,width-2):
        if x%4!=1:p.put(x,0,depth-1,STONE)
    for z in range(1,depth-1):
        p.put(0 if z%3 else width-1,0,z,CUT)
    p.entry("north",width//2,0,0,3)
    return p


def shaft(p,x,z,h,whole):
    p.column(x,z,0,h,wide=True,broken=not whole,motif=WAVE)
    if whole:
        p.put(x,h-1,z,KEY)
        p.put(x,h+1,z,slab(SAND_CUT_SLAB))
    elif h>=6:
        p.put(x,h-1,z,STONE)
        p.put(x+1,1,z+1,stair("west"))


def columns(corner):
    if corner:
        p=plot("peristyle","庭院折角柱群","Peristyle corner",13,10,
               "六座柱基绕过庭院转角，内侧保留海晶石铺边。","南排仅一柱保有完整柱冠，东翼高柱从颈部折断。")
        posts=[(2,2,3),(2,5,8),(2,8,11),(6,8,6),(10,8,2),(10,4,9)]
    else:
        p=plot("portico","断裂五柱门廊","Shattered portico",17,6,
               "五根柱子沿同一门面排列，两根保有波纹柱冠。","中柱仅存柱础，石鼓与断掉的檐口落在前方。")
        posts=[(2,3,5),(5,3,10),(8,3,2),(11,3,8),(14,3,6)]
    for i,(x,z,h) in enumerate(posts):
        shaft(p,x,z,h,i in ((2,) if corner else (1,3)))
    p.put(6,1,2,KEY);p.put(7,1,2,slab(RAW_SLAB))
    p.put(4,1,4,slab());p.put(9,1,2,stair("north"))
    return p


def gallery(double):
    p=plot("high_arcade" if double else "stoa_ruin",
           "双层水门拱廊" if double else "残缺滨海柱廊",
           "Two-storey arcade" if double else "Broken colonnade",17,7,
           "上下券洞共用墩轴，残存的后排柱托起二层步道。" if double else "前后两排柱础夹出旧街，断梁保留西段的回纹。",
           "东端楼板与最外侧一跨坍落，街面留有柱冠碎片。")
    if double:
        for x in (2,6,10,14):
            p.column(x,5,0,5 if x!=14 else 2,broken=x==14)
        for x in (3,7,11):p.arch(x,2,"x",3,0,4,key=WAVE)
        for x in (2,6,10,14):p.put(x,4,2,CUT)
        p.line(2,2,"x",13,5,KEY)
        p.rect(2,2,11,5,6,CUT);p.line(2,1,"x",10,6,slab(CUT_SLAB,True))
        for x in (3,7):p.arch(x,2,"x",3,6,4,key=TRIDENT)
        for x in (2,6,10):p.put(x,10,2,CUT)
        p.line(2,2,"x",9,11,BRICK);p.line(1,2,"x",8,12,slab())
        for x in (2,6,10):p.column(x,5,6,10 if x==2 else 8,broken=x!=2)
        p.breach(11,3,2.9,3,9)
    else:
        for z in (2,5):
            for i,x in enumerate((2,6,10,14)):
                h=([7,7,7,3] if z==2 else [7,7,4,2])[i]
                shaft(p,x,z,h,h==7)
            n=10 if z==2 else 6
            p.line(1,z,"x",n+1,8,KEY);p.line(1,z,"x",n,9,slab(CUT_SLAB))
        for x in (2,6):p.line(x,2,"z",4,8,CUT)
    p.put(12,1,4,KEY);p.put(13,1,3,slab(RAW_SLAB))
    return p


def arch(broken):
    p=plot("split_gate" if broken else "tide_gate",
           "折断城门" if broken else "潮纹拱门","Split gate" if broken else "Tide gate",11,6,
           "阶形券顶下留出五格门洞，两侧有护墩和波纹石带。","东墩上部和拱顶坠落。" if broken else "拱顶一角剥落，仍能看见中轴三叉戟。")
    for z in (2,3):
        p.arch(3,z,"x",5,0,5,key=TRIDENT)
        for x in (2,8):p.box(x,z,x,z,5,6,CUT)
        p.line(2,z,"x",7,7,KEY)
        p.put(5,7,z,TRIDENT)
        p.line(2,z,"x",6,8,slab(SAND_CUT_SLAB))
        for x in (1,9):
            p.box(x,z,x,z,1,4,CUT);p.put(x,5,z,WAVE)
    for x in (2,8):
        p.put(x,1,1,stair("south"));p.put(x,1,4,stair("north"))
    if broken:
        p.breach(7,2,3.4,4,3)
        p.put(7,1,4,TRIDENT);p.put(6,1,4,slab(RAW_SLAB))
    return p


def fallen():
    p=plot("fallen_shaft","倒塌的海纹柱","Fallen shaft",13,7,
           "柱身在两处折断，横卧石鼓向后错开一格。","柱础尚在原位，柱冠旁只剩破碎檐石。")
    shaft(p,2,3,2,False)
    p.line(4,3,"x",3,1,SMOOTH);p.line(7,4,"x",3,1,SMOOTH)
    p.put(10,1,4,WAVE);p.line(11,3,"z",3,1,CUT)
    p.put(10,2,4,slab(CUT_SLAB));p.put(8,1,2,slab(RAW_SLAB))
    p.put(5,1,5,stair("east"))
    return p


def ruins():
    return [columns(False),columns(True),gallery(False),gallery(True),arch(False),arch(True),fallen()]
