"""Author the five sparse, submerged whale skeletons for Java Edition 1.20.1."""
import gzip
from itertools import pairwise
from pathlib import Path
from struct import pack


DEST = Path(__file__).resolve().parents[2] / "src/main/resources/data/aquatic_expansion/structures/whale_fall"
WORM = ("aquatic_expansion:osedax_cluster", "waterlogged", "true")


class Skeleton:
    def __init__(self):
        self.cells = {}

    def bone(self, *points):
        """Join successive landmarks face to face. Bone grain follows the direction of each step."""
        for start, end in pairwise(points):
            delta = [b - a for a, b in zip(start, end)]
            steps = sorted(((i + 0.5) / abs(d), axis) for axis, d in enumerate(delta)
                           for i in range(abs(d)))
            pos = list(start)
            for _, axis in steps:
                state = ("minecraft:bone_block", "axis", "xyz"[axis])
                self.cells.setdefault(tuple(pos), state)
                pos[axis] += 1 if delta[axis] > 0 else -1
                self.cells.setdefault(tuple(pos), state)

    def skull(self, nose, rear, center=0, width=3, jaw_shift=0):
        """Tapered rostrum above two bowed jawbones, open orbits at the rear."""
        mid = (nose + rear) // 2
        self.bone((nose, 1, center), (mid, 1, center), (rear-2, 2, center), (rear, 2, center))
        for side in (-1, 1):
            offset = jaw_shift if side == 1 else 0
            self.bone((nose+offset, 0, center+side), (mid+offset, 0, center+side*(width-1)),
                      (rear-2+offset, 0, center+side*width), (rear+offset, 0, center+side*(width-1)))
            self.bone((rear-3, 1, center), (rear-2, 2, center+side*(width-1)),
                      (rear, 1, center+side*width), (rear, 0, center+side*(width-1)))
            self.bone((rear, 2, center), (rear, 2, center+side), (rear, 1, center+side*width))

    def ribs(self, x, center, side, profile):
        self.bone(*[(x, y, center + side*z) for z, y in profile])

    def worms(self, columns):
        # Grow each authored colony over adjacent exposed bone, leaving bare ribs between colonies.
        tops = {}
        for x, y, z in self.cells:
            tops[x, z] = max(y, tops.get((x, z), -1))
        for cx, cz in columns:
            center = tops[cx, cz]
            for (x, z), y in tops.items():
                if abs(x-cx) + abs(z-cz) <= 2 and abs(y-center) <= 1:
                    self.cells[x, y+1, z] = WORM


def arched():
    s = Skeleton()
    s.skull(0, 7)
    s.bone((7,2,0), (10,3,0), (17,3,0), (21,1,0), (24,0,0), (28,0,2))
    for x, width in [(9,3),(11,4),(13,4),(15,4),(17,3),(19,2)]:
        height = 2 if x in (9,19) else 3
        for side in (-1,1):
            s.ribs(x,0,side,[(0,height),(width-1,height),(width,height-1),(width,0),(width-1,0)])
    for side in (-1,1):
        s.bone((9,0,side*3),(10,0,side*4),(12,0,side*6))
    s.worms([(4,0),(5,0),(7,-1),(9,2),(11,4),(12,0),(13,3),(17,-3),(22,0)])
    return s


def side_rest():
    s = Skeleton()
    s.skull(0,6,-1,2,1)
    s.bone((6,1,-1),(8,0,-1),(17,0,-1),(20,0,0),(23,0,2),(25,0,4))
    for x, width in [(8,3),(10,4),(12,5),(14,5),(16,4),(18,3)]:
        # The upper half curls over the flank. The lower ribs lie flat, partly exposed.
        s.ribs(x,-1,1,[(0,0),(1,2),(2,3),(width,2),(width,1)])
        if x in (10,14,18):
            s.ribs(x,-1,-1,[(0,0),(2,0),(3,0)])
    s.bone((7,0,-3),(9,0,-5),(12,0,-6))
    s.worms([(3,-1),(5,-2),(8,-1),(10,-3),(12,-1),(12,1),(14,1),(16,-1),(23,2)])
    return s


def broken_back():
    s = Skeleton()
    s.skull(0,6)
    s.bone((6,2,0),(9,2,0),(15,2,0),(16,0,0))
    for x, width in [(8,3),(10,4),(12,4),(14,3)]:
        for side in (-1,1):
            tip = 1 if (x,side) == (12,1) else 0
            s.ribs(x,0,side,[(0,2),(width-1,2),(width,1),(width,tip)])
    # The detached lumbar and caudal series have slid sideways and rotated.
    s.bone((19,0,2),(21,1,3),(23,0,4),(25,0,5))
    s.bone((27,0,5),(29,0,6))
    for x,z in [(19,2),(23,4)]:
        s.bone((x,0,z-1),(x,0,z+1))
    s.bone((15,0,-3),(16,0,-4),(17,0,-4))
    s.worms([(2,0),(6,-1),(8,-3),(10,-4),(12,3),(14,0),(16,-4),(19,2),(23,4),(27,5)])
    return s


def silt_exposed():
    s = Skeleton()
    s.skull(0,5,0,2)
    # Only the top edges of the rib cage and intermittent vertebrae break the sediment line.
    s.bone((5,1,0),(7,0,0),(13,0,0))
    for x, side, width in [(7,-1,2),(8,1,3),(10,-1,3),(11,1,3),(13,-1,2),(14,1,2)]:
        s.ribs(x,0,side,[(1,0),(2,1),(width,1),(width+1,0)])
    s.bone((15,0,0),(17,0,0))
    s.bone((19,0,-1),(20,0,-1))
    s.bone((22,0,-2),(23,0,-2))
    s.worms([(2,0),(4,0),(7,-2),(8,2),(10,-3),(11,3),(13,-2),(16,0)])
    return s


def scattered():
    s = Skeleton()
    # Detached cranium and two displaced mandibles with a clear gap before the vertebrae.
    s.bone((0,0,-2),(3,0,-3),(7,0,-4))
    s.bone((1,0,2),(5,0,3),(8,0,2))
    s.bone((1,1,0),(4,1,0),(6,2,0),(7,1,-1),(7,0,-2))
    s.bone((4,1,0),(6,1,2),(7,0,1))
    s.bone((10,0,0),(11,1,0),(14,1,0),(15,0,1))
    s.ribs(11,0,-1,[(0,1),(2,2),(3,1),(3,0)])
    s.ribs(13,0,1,[(0,1),(2,1),(3,0)])
    for points in [
            [(11,0,3),(12,0,5),(15,0,6)],
            [(14,0,-3),(16,0,-5),(17,0,-5)],
            [(17,0,0),(18,0,1),(19,0,1)],
            [(21,0,2),(22,0,2)],
            [(24,0,3),(25,0,3)],
            [(12,0,-6),(14,0,-7)]]:
        s.bone(*points)
    s.worms([(2,0),(3,-3),(5,3),(6,0),(11,-2),(13,2),(14,0),(15,6),(17,-5),(19,1)])
    return s


def save(name, cells):
    # StructureTemplate NBT contains only the occupied cells; open rib cages preserve local water.
    def string(s):
        data = s.encode("utf-8")
        return pack(">H", len(data)) + data

    def tag(kind, key, value):
        return bytes([kind]) + string(key) + value

    def sequence(kind, values):
        return pack(">Bi", kind, len(values)) + b"".join(values)

    def coords(values):
        return sequence(3, [pack(">i", v) for v in values])

    low = tuple(map(min, zip(*cells)))
    size = tuple(b-a+1 for a,b in zip(low, map(max, zip(*cells))))
    assert max(size) <= 30 and low[1] == 0
    palette = sorted(set(cells.values()))
    states = [tag(8, "Name", string(block)) + tag(10, "Properties", tag(8, prop, string(value))+b"\0")+b"\0"
              for block, prop, value in palette]
    blocks = []
    for pos, state in sorted(cells.items(), key=lambda entry: (entry[0][1],entry[0][2],entry[0][0])):
        relative = tuple(b-a for a,b in zip(low,pos))
        blocks.append(tag(9,"pos",coords(relative)) + tag(3,"state",pack(">i",palette.index(state))) + b"\0")
    root = (tag(3,"DataVersion",pack(">i",3465)) + tag(9,"size",coords(size)) +
            tag(9,"palette",sequence(10,states)) + tag(9,"blocks",sequence(10,blocks)) +
            tag(9,"entities",sequence(10,[])) + b"\0")
    DEST.mkdir(parents=True, exist_ok=True)
    (DEST/f"{name}.nbt").write_bytes(gzip.compress(tag(10,"",root),mtime=0))
    print(name, size, "bones", len(cells)-list(cells.values()).count(WORM), "worms", list(cells.values()).count(WORM))


if __name__ == "__main__":
    for design in (arched, side_rest, broken_back, silt_exposed, scattered):
        save(design.__name__, design().cells)
