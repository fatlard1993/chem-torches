package justfatlard.chem_torches.gametest;

import static justfatlard.chem_torches.gametest.TorchesAndFire.tint;

import justfatlard.chem_torches.Additive;
import justfatlard.chem_torches.Campfires;
import justfatlard.chem_torches.Painting;
import justfatlard.chem_torches.Torches;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;

/**
 * A colour outlasts the trip away from it. Off to the Nether and back, a fed campfire and a coloured
 * torch are drawn in their colours again, and a plain campfire and torch standing at the same spots
 * in the Nether are drawn plain. With the world closed and opened again, both are still coloured:
 * the saved colours come back with their chunks and reach the client as it arrives.
 */
public final class Lasting implements FabricClientGameTest {
	/** Where the fed campfire and the coloured torch stand, the same spots in both dimensions. */
	private static BlockPos campfire;
	private static BlockPos torch;

	@Override
	public void runTest(ClientGameTestContext context) {
		// Builds a world of its own, so a smoke run, which reaches a world through SmokeTest, skips it.
		if (!Smoke.full()) return;

		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runCommand("gamemode creative @a");

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				// Up at 70, where both dimensions have room: a flat world's ground is below the Nether's floor.
				BlockPos feet = connection.getServerPlayer().blockPosition();
				campfire = new BlockPos(feet.getX() + 3, 70, feet.getZ());
				torch = new BlockPos(feet.getX() - 3, 70, feet.getZ());
				level.setBlock(campfire.below(), Blocks.STONE.defaultBlockState(), 3);
				level.setBlock(campfire, Blocks.CAMPFIRE.defaultBlockState(), 3);
				Campfires.colour(level, (CampfireBlockEntity) level.getBlockEntity(campfire), Additive.SULFUR);
				level.setBlock(torch.below(), Blocks.STONE.defaultBlockState(), 3);
				level.setBlock(torch, Blocks.TORCH.defaultBlockState(), 3);
				Torches.lit(level, torch, Additive.POTASSIUM);
			});
			context.waitTicks(5);
			BlockPos home = campfire.west(3);
			go(context, server, Level.OVERWORLD, "minecraft:overworld", home);
			drawn(context, "before leaving");

			// To the Nether, where a plain campfire and torch stand at the very same spots.
			server.runOnServer(s -> {
				ServerLevel nether = s.getLevel(Level.NETHER);
				for (BlockPos pos : BlockPos.betweenClosed(home.offset(-5, -1, -3), home.offset(5, 3, 3))) {
					nether.setBlock(pos, pos.getY() == home.getY() - 1 ? Blocks.NETHERRACK.defaultBlockState()
						: Blocks.AIR.defaultBlockState(), 3);
				}
				nether.setBlock(campfire, Blocks.CAMPFIRE.defaultBlockState(), 3);
				nether.setBlock(torch, Blocks.TORCH.defaultBlockState(), 3);
			});
			go(context, server, Level.NETHER, "minecraft:the_nether", home);
			check(tint(context, campfire) == Painting.UNPAINTED, "in the Nether, a plain campfire where a blue one "
				+ "stands at home is drawn " + hex(tint(context, campfire)));
			check(tint(context, torch) == Painting.UNPAINTED, "in the Nether, a plain torch where a potassium one "
				+ "stands at home is drawn " + hex(tint(context, torch)));

			go(context, server, Level.OVERWORLD, "minecraft:overworld", home);
			drawn(context, "back from the Nether");
			save = world.getWorldSave();
		}

		// Closed and opened again.
		try (TestSingleplayerContext again = save.open()) {
			TestServerContext server = again.getServer();
			context.waitFor(client -> client.level != null
				&& client.level.getBlockState(campfire).is(Blocks.CAMPFIRE)
				&& client.level.getBlockState(torch).is(Blocks.TORCH));
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				check(Campfires.at(level, campfire).orElse(null) == Additive.SULFUR, "a reopened world lost the campfire's sulfur");
				check(Torches.at(level, torch) == Additive.POTASSIUM, "a reopened world lost the torch's potassium");
			});
			drawn(context, "in the world opened again");
		}
	}

	private static void go(ClientGameTestContext context, TestServerContext server,
			ResourceKey<Level> dimension, String name, BlockPos to) {
		server.runCommand("execute in %s run tp @a %d %d %d".formatted(name, to.getX(), to.getY(), to.getZ()));
		// The client seeing the campfire and the torch is all a tint needs; drawing the whole view of
		// a fresh Nether without a graphics card outlasts the framework's wait.
		context.waitFor(client -> client.level != null && client.level.dimension() == dimension
			&& client.level.getBlockState(campfire).is(Blocks.CAMPFIRE)
			&& client.level.getBlockState(torch).is(Blocks.TORCH));
		context.waitTicks(10);
	}

	private static void drawn(ClientGameTestContext context, String when) {
		int fire = tint(context, Lasting.campfire);
		check(fire == Additive.SULFUR.argb, when + ", the sulfur campfire is drawn " + hex(fire));
		int flame = tint(context, Lasting.torch);
		check(flame == Additive.POTASSIUM.argb, when + ", the potassium torch is drawn " + hex(flame));
	}

	private static String hex(int argb) {
		return String.format("%08X", argb);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}
}
