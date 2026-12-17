package justfatlard.chem_torches.gametest;

import justfatlard.chem_torches.Additive;
import justfatlard.chem_torches.Campfires;
import justfatlard.chem_torches.Torches;
import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The picture for the readme and the mod page: a plain campfire at dusk, and beside it one of every
 * colour a fire can be fed, each with a torch of its colour on a post behind it.
 */
public final class Showcase implements FabricClientGameTest {
	private static final long SEED = 20261216L;
	private static final int DUSK = 13200;

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			Pictures.stage(context, server, DUSK);

			int fires = Additive.values().length + 1;
			BlockPos at = server.computeOnServer(s -> {
				BlockPos spawn = connection.getServerPlayer().blockPosition();
				return Pictures.dryGround(s.overworld(), spawn.getX(), spawn.getZ(), 24);
			});
			if (at == null) throw new AssertionError("no dry ground near spawn");
			Vec3[] camera = new Vec3[1];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Pictures.clearAround(level, at, fires + 3, 6);
				// One level of ground for the whole row and the camera's side of it, so no fire
				// sits in a dip the clearing left.
				for (BlockPos pos : BlockPos.betweenClosed(at.offset(-fires - 2, -1, -4), at.offset(fires + 2, -1, 10))) {
					level.setBlock(pos.below(), Blocks.DIRT.defaultBlockState(), 3);
					level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
					for (int up = 1; up <= 4; up++) level.setBlock(pos.above(up), Blocks.AIR.defaultBlockState(), 3);
				}
				for (int i = 0; i < fires; i++) {
					BlockPos fire = at.offset(2 * i - fires + 1, 0, 0);
					level.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState(), 3);
					BlockPos post = fire.north(2);
					level.setBlock(post, Blocks.STONE_BRICKS.defaultBlockState(), 3);
					if (i == 0) {
						level.setBlock(post.above(), Blocks.TORCH.defaultBlockState(), 3);
						continue;
					}
					Additive additive = Additive.values()[i - 1];
					Campfires.colour(level, (CampfireBlockEntity) level.getBlockEntity(fire), additive);
					if (additive == Additive.COPPER) {
						level.setBlock(post.above(), Blocks.COPPER_TORCH.defaultBlockState(), 3);
					} else {
						level.setBlock(post.above(), Blocks.TORCH.defaultBlockState(), 3);
						Torches.lit(level, post.above(), additive);
					}
				}
				camera[0] = Pictures.vantage(level, Vec3.atCenterOf(at), 7, 0.5, 0);
			});
			if (camera[0] == null) throw new AssertionError("nowhere to see the campfires from");
			Pictures.look(server, camera[0], Vec3.atCenterOf(at).add(0, 0.1, -1));
			Pictures.shoot(context, connection, "campfires");
		}
	}
}
