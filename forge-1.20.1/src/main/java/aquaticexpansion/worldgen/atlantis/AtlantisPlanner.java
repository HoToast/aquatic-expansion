package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.worldgen.atlantis.AtlantisCatalog.Category;
import aquaticexpansion.worldgen.atlantis.AtlantisCatalog.Family;
import aquaticexpansion.worldgen.atlantis.AtlantisCatalog.Gate;
import aquaticexpansion.worldgen.atlantis.AtlantisCatalog.Lot;
import aquaticexpansion.worldgen.atlantis.AtlantisCatalog.Module;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

final class AtlantisPlanner {
    enum Scale {
        SMALL(6, 8, 12, 1, 0, 64, 16, 130, 12),
        MEDIUM(4, 16, 24, 1, 1, 88, 32, 245, 22),
        LARGE(2, 32, 48, 3, 2, 112, 58, 470, 32),
        EXTRA_LARGE(1, 64, 96, 4, 3, 128, 106, 860, 52);

        private static final int TOTAL_WEIGHT = Arrays.stream(values()).mapToInt(scale -> scale.weight).sum();
        final int weight, minBudget, maxBudget, mediums, landmarks, radius, roadLimit, lengthLimit, connections;
        Scale(int weight, int minBudget, int maxBudget, int mediums, int landmarks, int radius,
              int roadLimit, int lengthLimit, int connections) {
            this.weight = weight; this.minBudget = minBudget; this.maxBudget = maxBudget;
            this.mediums = mediums; this.landmarks = landmarks; this.radius = radius;
            this.roadLimit = roadLimit; this.lengthLimit = lengthLimit; this.connections = connections;
        }

        static Scale draw(RandomSource random) {
            int ticket = random.nextInt(TOTAL_WEIGHT);
            for (var scale : values()) {
                ticket -= scale.weight;
                if (ticket < 0) return scale;
            }
            throw new AssertionError();
        }

        int familyLimit(Family family) {
            return this == EXTRA_LARGE && family.category() != Category.LARGE
                    ? family.maximum() * 2 : family.maximum();
        }
    }

    record Plan(Scale scale, int budget, int spent, List<Lot> lots) {}
    private static final int LAYOUT_RETRIES = 3, TRIALS_PER_LAYOUT = 2200, EXTRA_LARGE_TRIALS = 8800, ROUTES_PER_PORT = 12;
    private static final String ROADS = "infrastructure/roads/";
    private final AtlantisCatalog catalog;
    private final AtlantisSeabed bed;
    private final RandomSource random;
    private final BlockPos center;
    private final Scale scale;
    private final int budget;
    private final int trialLimit;
    private int trials;

    AtlantisPlanner(AtlantisCatalog catalog, AtlantisSeabed bed, RandomSource random, BlockPos center,
                    Scale scale, int budget) {
        this.catalog = catalog; this.bed = bed; this.random = random; this.center = center;
        this.scale = scale; this.budget = budget;
        trialLimit = scale == Scale.EXTRA_LARGE ? EXTRA_LARGE_TRIALS : TRIALS_PER_LAYOUT;
    }

    Plan plan() {
        Plan best = null;
        for (int attempt = 0; attempt < LAYOUT_RETRIES; attempt++) {
            trials = 0;
            var plaza = catalog.module(scale == Scale.SMALL ? "infrastructure/plazas/square" : "infrastructure/plazas/agora");
            var rotation = Rotation.getRandom(random);
            var middle = new BlockPos(plaza.size().getX() / 2, 0, plaza.size().getZ() / 2);
            var square = bed.fit(plaza.at(center.subtract(middle.rotate(rotation)), rotation), 3);
            if (square == null) continue;
            var layout = new Layout(square);
            while (layout.spent < budget && layout.buildings < scale.connections && !layout.ports.isEmpty()) {
                var required = layout.required();
                var choices = new ArrayList<Family>();
                for (var family : catalog.families) {
                    if (layout.available(family, required)) choices.add(family);
                }
                boolean added = false;
                while (!choices.isEmpty() && trials < trialLimit) {
                    var family = takeWeighted(choices, required == null);
                    var variants = new ArrayList<>(family.variants());
                    shuffle(variants);
                    variants.sort(java.util.Comparator.comparingInt(m -> layout.copies.getOrDefault(m, 0)));
                    for (var module : variants) {
                        if (layout.attach(family, module)) { added = true; break; }
                    }
                    if (added) break;
                }
                if (!added) break;
            }
            if (layout.required() == null && layout.buildings >= 2 && (best == null || layout.spent > best.spent())) {
                best = new Plan(scale, budget, layout.spent, List.copyOf(layout.lots));
                if (layout.spent == budget) break;
            }
        }
        return best == null ? null : decorate(best);
    }

    // Counts are inclusive. Draw from a separate weighted bag, once per type before repeating.
    private record Ruin(String name, int weight) {}
    private static final List<Ruin> RUINS = List.of(
            new Ruin("portico", 24), new Ruin("peristyle", 20), new Ruin("stoa_ruin", 15),
            new Ruin("high_arcade", 14), new Ruin("tide_gate", 10), new Ruin("split_gate", 8),
            new Ruin("fallen_shaft", 9));

    private Plan decorate(Plan plan) {
        int count = switch (scale) {
            case SMALL -> random.nextIntBetweenInclusive(0, 1);
            case MEDIUM -> random.nextIntBetweenInclusive(1, 3);
            case LARGE -> random.nextIntBetweenInclusive(3, 6);
            case EXTRA_LARGE -> random.nextIntBetweenInclusive(5, 10);
        };
        var lots = new ArrayList<>(plan.lots());
        var bag = new ArrayList<Ruin>();
        bed.beginDecorations(count);
        for (int i = 0; i < count; i++) {
            if (bag.isEmpty()) bag.addAll(RUINS);
            int roll = random.nextInt(bag.stream().mapToInt(Ruin::weight).sum());
            int k = 0;
            while ((roll -= bag.get(k).weight()) >= 0) k++;
            var module = catalog.module("infrastructure/decorations/" + bag.remove(k).name());
            // Alternate street gaps with the outward side of a plot. Never expand the city radius.
            for (int attempt = 0; attempt < 32; attempt++) {
                var anchor = plan.lots().get(random.nextInt(plan.lots().size())).box();
                var side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
                if ((i & 1) == 0 && attempt < 16 && side.getStepX() * (anchor.getCenter().getX() - center.getX())
                        + side.getStepZ() * (anchor.getCenter().getZ() - center.getZ()) < 0) continue;
                int radius = (side.getAxis() == Direction.Axis.X ? anchor.getXSpan() : anchor.getZSpan()) / 2;
                var edge = anchor.getCenter().relative(side, radius + random.nextIntBetweenInclusive(6, 11))
                        .relative(side.getClockWise(), random.nextIntBetweenInclusive(-7, 7));
                var proposal = module.connect(new Gate(edge, side, 1), 0);
                var box = proposal.box();
                if (!withinCity(box) || lots.stream().anyMatch(other -> conflict(proposal, other, false))) continue;
                int floor = bed.bed(box.getCenter().getX(), box.getCenter().getZ());
                if (floor == Integer.MIN_VALUE) continue;
                var seated = bed.fit(proposal.atY(floor), 3);
                if (seated != null) {
                    lots.add(seated);
                    break;
                }
            }
        }
        return new Plan(scale, budget, plan.spent(), List.copyOf(lots));
    }

    private boolean withinCity(BoundingBox b) {
        return b.minX() >= center.getX() - scale.radius && b.maxX() <= center.getX() + scale.radius
                && b.minZ() >= center.getZ() - scale.radius && b.maxZ() <= center.getZ() + scale.radius;
    }

    private <T> void shuffle(List<T> list) {
        for (int i = list.size() - 1; i > 0; i--) Collections.swap(list, i, random.nextInt(i + 1));
    }

    private Family takeWeighted(List<Family> pool, boolean fillingBudget) {
        boolean favorHigherCost = fillingBudget && scale == Scale.EXTRA_LARGE;
        int ticket = random.nextInt(pool.stream().mapToInt(family -> familyWeight(family, favorHigherCost)).sum());
        for (int i = 0; i < pool.size(); i++) {
            ticket -= familyWeight(pool.get(i), favorHigherCost);
            if (ticket < 0) return pool.remove(i);
        }
        throw new AssertionError();
    }

    private static int familyWeight(Family family, boolean favorHigherCost) {
        return favorHigherCost ? family.weight() * family.cost() : family.weight();
    }

    private static boolean conflict(Lot a, Lot b, boolean connected) {
        int padding = connected ? 0 : a.module().setback() + b.module().setback();
        var box = b.box();
        return a.box().intersects(box.minX() - padding, box.minZ() - padding, box.maxX() + padding, box.maxZ() + padding);
    }

    private final class Layout {
        final List<Lot> lots = new ArrayList<>();
        final List<Gate> ports = new ArrayList<>();
        final Map<Family, Integer> counts = new HashMap<>();
        final Map<Module, Integer> copies = new HashMap<>();
        final Map<Category, Integer> categories = new EnumMap<>(Category.class);
        int spent, buildings, roadCount, streetLength;

        Layout(Lot square) {
            lots.add(square);
            for (int i = 0; i < square.module().entrances().size(); i++) ports.add(square.gate(i));
        }

        int need(Category category) {
            int minimum = category == Category.LARGE ? scale.landmarks : scale.mediums;
            return Math.max(0, minimum - categories.getOrDefault(category, 0));
        }

        Category required() {
            if (need(Category.LARGE) > 0) return Category.LARGE;
            return need(Category.MEDIUM) > 0 ? Category.MEDIUM : null;
        }

        boolean available(Family family, Category required) {
            if (counts.getOrDefault(family, 0) >= scale.familyLimit(family) || spent + family.cost() > budget
                    || (required != null && family.category() != required)) return false;
            int reserved = 0;
            for (var category : List.of(Category.LARGE, Category.MEDIUM)) {
                int needed = need(category) - (family.category() == category ? 1 : 0);
                if (needed <= 0) continue;
                var costs = new ArrayList<Integer>();
                for (var other : catalog.families) {
                    if (other.category() != category) continue;
                    int remaining = scale.familyLimit(other) - counts.getOrDefault(other, 0) - (other == family ? 1 : 0);
                    for (int j = 0; j < Math.min(remaining, needed); j++) costs.add(other.cost());
                }
                if (costs.size() < needed) return false;
                Collections.sort(costs);
                for (int i = 0; i < needed; i++) reserved += costs.get(i);
            }
            return spent + family.cost() + reserved <= budget;
        }

        boolean fits(Lot lot) {
            if (!withinCity(lot.box())) return false;
            for (var placed : lots) if (conflict(lot, placed, false)) return false;
            return true;
        }

        boolean attach(Family family, Module building) {
            var gates = new ArrayList<>(ports);
            shuffle(gates);
            // Rotate between ports before retrying the same blocked side of a square.
            for (int trial = 0; trial < ROUTES_PER_PORT; trial++) {
                for (var start : gates) {
                    if (++trials > trialLimit) return false;
                    var route = new Route(start);
                    if (!route.extend(trial)) continue;
                    var proposed = building.connect(route.tip, 0);
                    if (!fits(proposed) || route.obstructs(proposed)) continue;
                    var lot = route.seat(building);
                    if (lot == null) continue;
                    ports.remove(start);
                    ports.addAll(route.branches);
                    lots.addAll(route.streets);
                    lots.add(lot);
                    streetLength += route.length;
                    roadCount += route.streets.size();
                    buildings++;
                    spent += building.sizeCost();
                    counts.merge(family, 1, Integer::sum);
                    copies.merge(building, 1, Integer::sum);
                    categories.merge(building.category(), 1, Integer::sum);
                    return true;
                }
            }
            return false;
        }

        /** Streets and their unused side gates become permanent only together with a reachable building. */
        private final class Route {
            final List<Lot> streets = new ArrayList<>(4);
            final List<Gate> branches = new ArrayList<>();
            final List<Connection> connections = new ArrayList<>(4);
            final Gate start;
            Gate tip;
            int length;
            Route(Gate start) { this.start = start; tip = start; }

            boolean obstructs(Lot building) {
                for (int i = 0; i < streets.size(); i++)
                    if (conflict(building, streets.get(i), i == streets.size() - 1)) return true;
                return false;
            }

            boolean extend(int trial) {
                // The through street survives a side-lot attachment. The access lane keeps the
                // frontage and its setback clear of the next junction, even beside a 49-block arena.
                if (trial == 0 || trial == 1 || trial == 3 || trial >= 6) {
                    int lead = switch (trial) {
                        case 0, 7 -> 0;
                        case 1, 6 -> 1;
                        case 3, 8, 9 -> 2;
                        default -> 3;
                    };
                    for (int i = 0; i < lead; i++) if (!street("terrace_steps", Exit.FORWARD)) return false;
                    return street(random.nextBoolean() ? "tee" : "cross", Exit.SIDE)
                            && street("terrace_steps", Exit.FORWARD);
                }
                if (trial >= 3 && !street(trial % 2 == 0 ? "straight" : "tee", Exit.FORWARD)) return false;
                String shape = switch ((trial + random.nextInt(3)) % 6) {
                    case 0 -> "cross";
                    case 1, 2 -> "tee";
                    case 3 -> "straight";
                    case 4 -> "corner";
                    default -> "terrace_steps";
                };
                return street(shape, Exit.ANY);
            }

            boolean street(String shape, Exit exitType) {
                var ahead = tip.floor().relative(tip.outward(), 10);
                int incoming = 0;
                if (shape.equals("terrace_steps")) {
                    int next = bed.nearbyBed(ahead.getX(), ahead.getZ());
                    if (next == Integer.MIN_VALUE) return false;
                    if (Math.abs(next - tip.floor().getY()) < 2) shape = "straight";
                    else if (next < tip.floor().getY()) incoming = 1;
                } else if (shape.equals("tee") && exitType == Exit.SIDE) {
                    incoming = 1 + random.nextInt(2);
                } else if (!shape.equals("straight")) {
                    incoming = random.nextInt(catalog.module(ROADS + shape).entrances().size());
                }
                var road = catalog.module(ROADS + shape);
                int span = Math.max(road.size().getX(), road.size().getZ());
                if (roadCount + streets.size() + 1 > scale.roadLimit || streetLength + length + span > scale.lengthLimit)
                    return false;
                var proposed = road.connect(tip, incoming);
                if (!fits(proposed)) return false;
                for (var previous : streets) if (conflict(proposed, previous, true)) return false;
                var exits = new ArrayList<Gate>();
                for (int i = 0; i < road.entrances().size(); i++) if (i != incoming) exits.add(proposed.gate(i));
                var next = exits.get(random.nextInt(exits.size()));
                for (var exit : exits) {
                    if (exitType == Exit.FORWARD && exit.outward() == tip.outward()) next = exit;
                    if (exitType == Exit.SIDE && exit.outward().getAxis() != tip.outward().getAxis()) {
                        next = exit;
                        if (random.nextBoolean()) break;
                    }
                }
                int outgoing = 0;
                while (!proposed.gate(outgoing).equals(next)) outgoing++;
                connections.add(new Connection(incoming, outgoing));
                streets.add(proposed);
                length += span;
                tip = next;
                return true;
            }

            Lot seat(Module building) {
                // Most failed plots collide in X/Z. Do not sample the seabed of their speculative streets.
                tip = start;
                for (int i = 0; i < streets.size(); i++) {
                    var road = streets.get(i).module();
                    var link = connections.get(i);
                    var segment = bed.fit(road.connect(tip, link.incoming()), 1);
                    if (segment == null) return null;
                    streets.set(i, segment);
                    for (int j = 0; j < road.entrances().size(); j++) {
                        if (j != link.incoming() && j != link.outgoing()) branches.add(segment.gate(j));
                    }
                    tip = segment.gate(link.outgoing());
                }
                return bed.fit(building.connect(tip, 0), 1);
            }
        }
    }
    private record Connection(int incoming, int outgoing) {}
    private enum Exit { ANY, FORWARD, SIDE }
}
