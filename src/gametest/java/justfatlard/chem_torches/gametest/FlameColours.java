package justfatlard.chem_torches.gametest;

import justfatlard.chem_torches.Additive;
import justfatlard.chem_torches.ChemTorches;
import justfatlard.chem_torches.Painting;
import justfatlard.chem_torches.Campfires;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Feeding a campfire colours its flame on the client, and only a lit plain campfire takes a feed.
 * One of a colour is spent once: the same again costs nothing. Putting the fire out washes the
 * colour away, and so does breaking it, so a new fire in its place starts plain.
 */
public final class FlameColours implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, ChemTorches.MOD_ID, session -> {
			BlockPos[] fire = new BlockPos[1];

			session.onServer(server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				player.setGameMode(GameType.SURVIVAL);
				fire[0] = player.blockPosition().relative(player.getDirection(), 2);
				level.setBlock(fire[0], Blocks.CAMPFIRE.defaultBlockState(), 3);
				check(level.getBlockState(fire[0]).getValue(CampfireBlock.LIT), "a placed campfire is not lit");
			});
			session.waitTicks(5);
			check(tint(session, fire[0]) == Painting.UNPAINTED, "an unfed campfire's colour layer is drawn: "
				+ hex(tint(session, fire[0])));
			// Left out, not just see-through: Sodium draws every tint opaque, and the layer showed grey.
			check(TorchesAndFire.faces(session.context(), fire[0], 1) > 0, "an unfed campfire gives none of vanilla's flame");
			check(TorchesAndFire.tintedFaces(session.context(), fire[0]) == 0, "an unfed campfire gives "
				+ TorchesAndFire.tintedFaces(session.context(), fire[0]) + " faces of its colour layer");

			session.onServer(server -> {
				ServerLevel level = server.overworld();
				ItemStack held = feed(session.player(), fire[0], Items.COPPER_INGOT, 2);
				check(held.getCount() == 1, "copper fed to a campfire left " + held.getCount() + " of 2");
				check(Campfires.at(level, fire[0]).orElse(null) == Additive.COPPER, "copper did not take");

				held = feed(session.player(), fire[0], Items.RAW_COPPER, 1);
				check(held.getCount() == 1, "more copper on a copper fire was spent");
			});
			session.waitTicks(5);
			check(tint(session, fire[0]) == Additive.COPPER.argb, "a copper fire is drawn "
				+ hex(tint(session, fire[0])) + ", not copper's green");
			check(TorchesAndFire.tintedFaces(session.context(), fire[0]) > 0, "a copper fire gives no faces of its colour layer");
			// Vanilla's orange is left out, not covered: its planes showed through where the coloured ones cross.
			check(TorchesAndFire.faces(session.context(), fire[0], 1) == 0, "a copper fire still gives "
				+ TorchesAndFire.faces(session.context(), fire[0], 1) + " faces of vanilla's flame");

			session.onServer(server -> {
				ItemStack held = feed(session.player(), fire[0], Items.SULFUR, 1);
				check(held.isEmpty(), "sulfur on a copper fire was not spent");
			});
			session.waitTicks(5);
			check(tint(session, fire[0]) == Additive.SULFUR.argb, "sulfur on a copper fire is drawn "
				+ hex(tint(session, fire[0])) + ", not sulfur's blue");

			// A shovel puts it out, through vanilla's own douse, and the colour goes with it.
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				feed(session.player(), fire[0], Items.WOODEN_SHOVEL, 1);
				check(!level.getBlockState(fire[0]).getValue(CampfireBlock.LIT), "the shovel did not put the fire out");
				check(Campfires.at(level, fire[0]).isEmpty(), "a doused fire kept its colour");

				// Unlit, it takes nothing.
				ItemStack held = feed(session.player(), fire[0], Items.POISONOUS_POTATO, 1);
				check(held.getCount() == 1 && Campfires.at(level, fire[0]).isEmpty(), "an unlit campfire took a poisonous potato");

				level.setBlock(fire[0], level.getBlockState(fire[0]).setValue(CampfireBlock.LIT, true), 3);
				feed(session.player(), fire[0], Items.REDSTONE, 1);
				check(Campfires.at(level, fire[0]).orElse(null) == Additive.STRONTIUM, "a relit fire did not take redstone");

				held = feed(session.player(), fire[0], Items.GUNPOWDER, 1);
				check(held.getCount() == 1 && Campfires.at(level, fire[0]).orElse(null) == Additive.STRONTIUM, "a campfire still takes gunpowder");
				held = feed(session.player(), fire[0], Items.POTATO, 1);
				check(held.isEmpty() && ((CampfireBlockEntity) level.getBlockEntity(fire[0])).getItems().stream().anyMatch(food -> food.is(Items.POTATO)),
					"a potato held to a campfire was not put on to bake");
				check(Campfires.at(level, fire[0]).orElse(null) == Additive.STRONTIUM, "a potato put on to bake changed the flame");
				held = feed(session.player(), fire[0], Items.POISONOUS_POTATO, 1);
				check(held.isEmpty() && Campfires.at(level, fire[0]).orElse(null) == Additive.POTASSIUM, "a poisonous potato did not turn the fire lilac");
				feed(session.player(), fire[0], Items.REDSTONE, 1);
			});
			session.waitTicks(5);
			check(tint(session, fire[0]) == Additive.STRONTIUM.argb, "a relit fire fed redstone is drawn "
				+ hex(tint(session, fire[0])));

			// Broken and built again: the new fire is plain, on the server and on the screen.
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				level.destroyBlock(fire[0], false);
				// The potato that was baking, which would fall into the new fire and turn it lilac.
				level.getEntitiesOfClass(ItemEntity.class, new AABB(fire[0]).inflate(2)).forEach(ItemEntity::discard);
				level.setBlock(fire[0], Blocks.CAMPFIRE.defaultBlockState(), 3);
				check(Campfires.at(level, fire[0]).isEmpty(), "a campfire built where a red one stood is red");
			});
			session.waitTicks(5);
			check(tint(session, fire[0]) == Painting.UNPAINTED, "a campfire built where a red one stood is drawn "
				+ hex(tint(session, fire[0])));

			// A soul campfire is left alone: its blue is its own.
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				level.setBlock(fire[0], Blocks.SOUL_CAMPFIRE.defaultBlockState(), 3);
				ItemStack held = feed(session.player(), fire[0], Items.COPPER_INGOT, 1);
				check(held.getCount() == 1 && Campfires.at(level, fire[0]).isEmpty(), "a soul campfire took copper");
			});
		});
	}

	/** Use a stack of something on the fire, as a right click would, and hand back what is left of it. */
	private static ItemStack feed(ServerPlayer player, BlockPos pos, Item item, int count) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, count));
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
		return player.getMainHandItem();
	}

	private static int tint(Smoke.Session session, BlockPos pos) {
		return TorchesAndFire.tint(session, pos);
	}

	private static String hex(int argb) {
		return String.format("%08X", argb);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}
}
