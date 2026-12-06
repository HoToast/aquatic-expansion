package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CoastalIslandsGameTest {
    @GameTest(template = "sea_platinum_test")
    public static void connectedLandAndCoastClearance(GameTestHelper test) {
        var island = new CoastalIslands((x, z) -> x >= -128 && x < 0 && z >= 0 && z < 128);
        test.assertFalse(island.isMainland(-1, 0), "512 by 512, including the far diagonal, is an island");
        test.assertTrue(island.limitRadius(0, 0, 150, 96, 256) == 150, "Island imposed a continental buffer");
        var chain = new CoastalIslands((x, z) -> z == 0 && x % 12 == 0);
        test.assertFalse(chain.isMainland(0, 0), "Ocean channels separate neighboring islands");
        var cape = new CoastalIslands((x, z) -> x == z && x <= 0 && x >= -110 || x <= -110 && z <= -110);
        test.assertTrue(cape.isMainland(0, 0), "One-quart isthmus connects cape to mainland");
        var narrow = new CoastalIslands((x, z) -> x == -1 && z >= -64 && z <= 64);
        test.assertTrue(narrow.isMainland(-1, 0), "516-block connected span must count as mainland");
        test.assertTrue(narrow.limitRadius(340, 0, 192, 96, 256) < 96, "Missed thin coast between coarse probes");
        test.assertTrue(narrow.limitRadius(600, 0, 192, 96, 256) == 192, "Distant thin coast rejected safe disk");
        test.succeed();
    }
}
