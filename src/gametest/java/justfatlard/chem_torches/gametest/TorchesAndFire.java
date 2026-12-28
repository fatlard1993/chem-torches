package justfatlard.chem_torches.gametest;

import java.util.List;

import justfatlard.chem_torches.Additive;
import justfatlard.chem_torches.Campfires;
import justfatlard.chem_torches.ChemTorches;
import justfatlard.chem_torches.Painting;
import justfatlard.chem_torches.Torches;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A coloured torch places a vanilla torch, standing or on a wall, drawn its colour, and gives itself
 * back however it comes down. Thrown into fire, a chem colours the fire round it until that fire
 * goes out; thrown onto a lit campfire, one is taken, as by hand.
 */
public final class TorchesAndFire implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, ChemTorches.MOD_ID, session -> {
			BlockPos[] at = new BlockPos[1];
			BlockPos[] standing = new BlockPos[1];
			BlockPos[] onWall = new BlockPos[1];
			Item sulfurTorch = Torches.ITEMS.get(Additive.SULFUR);
			Item sodiumTorch = Torches.ITEMS.get(Additive.SODIUM);

			session.onServer(server -> {
				check(server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE,
					ChemTorches.id("sulfur_torch"))).isPresent(), "the sulfur torch has no recipe");
				check(crafted(server, Items.POTATO).is(Torches.ITEMS.get(Additive.POTASSIUM)), "a potato over coal and a stick makes " + crafted(server, Items.POTATO));
				check(crafted(server, Items.POISONOUS_POTATO).is(Torches.ITEMS.get(Additive.POTASSIUM)), "a poisonous potato over coal and a stick makes " + crafted(server, Items.POISONOUS_POTATO));
				check(crafted(server, Items.GUNPOWDER).isEmpty(), "gunpowder over coal and a stick still makes " + crafted(server, Items.GUNPOWDER));
				check(!Torches.ITEMS.containsKey(Additive.COPPER), "copper has a torch of its own, beside vanilla's");

				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				player.setGameMode(GameType.SURVIVAL);
				at[0] = player.blockPosition().relative(player.getDirection(), 3);
				BlockPos post = at[0];
				level.setBlock(post, Blocks.STONE.defaultBlockState(), 3);

				ItemStack held = use(player, post, Direction.UP, sulfurTorch, 2);
				standing[0] = post.above();
				check(level.getBlockState(standing[0]).is(Blocks.TORCH), "a sulfur torch placed no torch on top");
				check(held.getCount() == 1, "placing a sulfur torch left " + held.getCount() + " of 2");
				check(Torches.at(level, standing[0]) == Additive.SULFUR, "the torch placed is not sulfur's");
				ItemStack picked = level.getBlockState(standing[0]).getCloneItemStack(level, standing[0], false);
				check(picked.is(sulfurTorch), "picking a sulfur torch gives " + picked);
				if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("block-tip")) {
					BlockState torchState = level.getBlockState(standing[0]);
					ServerPlayer looking = server.getPlayerList().getPlayers().getFirst();
					String named = justfatlard.block_tip.api.BlockTipApi.nameFor(level, standing[0], torchState, looking);
					check(sulfurTorch.getDescriptionId().equals(named), "Block Tip names a sulfur torch " + named);
					ItemStack drawn = justfatlard.block_tip.api.BlockTipApi.iconFor(level, standing[0], torchState, looking);
					check(drawn != null && drawn.is(sulfurTorch), "Block Tip draws a sulfur torch as " + drawn);
				}

				Direction side = player.getDirection().getOpposite();
				use(player, post, side, sodiumTorch, 1);
				onWall[0] = post.relative(side);
				check(level.getBlockState(onWall[0]).is(Blocks.WALL_TORCH), "a sodium torch put no torch on the wall");
				check(Torches.at(level, onWall[0]) == Additive.SODIUM, "the wall torch is not sodium's");
			});
			session.waitTicks(5);
			check(tint(session, standing[0]) == Additive.SULFUR.argb, "a sulfur torch is drawn " + hex(tint(session, standing[0])));
			check(tint(session, onWall[0]) == Additive.SODIUM.argb, "a sodium wall torch is drawn " + hex(tint(session, onWall[0])));

			// Its flame: grey under the tint, or blue over vanilla's orange comes out all but black.
			String[] flame = session.context().computeOnClient(client -> new String[] {
				flameAt(client, standing[0]), flameAt(client, standing[0].above(3))});
			check(flame[0].startsWith("minecraft:flame_grey"), "a sulfur torch's flame wears " + flame[0]);
			check(flame[0].endsWith(hex(Additive.SULFUR.argb).substring(2)), "a sulfur torch's flame is coloured " + flame[0]);
			check(flame[1].startsWith("minecraft:flame "), "a flame away from any colour wears " + flame[1]);

			// Knocking the post out takes both torches down with it: the wall one loses its wall,
			// the standing one its floor. Each comes back as itself.
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				level.destroyBlock(at[0], false);
			});
			session.waitTicks(5);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				List<ItemEntity> dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(at[0]).inflate(3));
				check(dropped.stream().anyMatch(e -> e.getItem().is(sulfurTorch)), "a fallen sulfur torch did not drop itself: " + names(dropped));
				check(dropped.stream().anyMatch(e -> e.getItem().is(sodiumTorch)), "a fallen sodium torch did not drop itself: " + names(dropped));
				check(dropped.stream().noneMatch(e -> e.getItem().is(Items.TORCH)), "a coloured torch dropped a plain one: " + names(dropped));
				dropped.forEach(ItemEntity::discard);
				check(Torches.at(level, standing[0]) == null && Torches.at(level, onWall[0]) == null, "a fallen torch kept its colour");

				// A coloured torch broken and a plain one set in its place, in one tick: it is plain.
				level.setBlock(at[0], Blocks.STONE.defaultBlockState(), 3);
				level.setBlock(standing[0], Blocks.TORCH.defaultBlockState(), 3);
				Torches.lit(level, standing[0], Additive.CALCIUM);
				level.destroyBlock(standing[0], false);
				level.setBlock(standing[0], Blocks.TORCH.defaultBlockState(), 3);
			});
			session.waitTicks(5);
			session.onServer(server -> check(Torches.at(server.overworld(), standing[0]) == null,
				"a plain torch set where a calcium one was broken that tick is calcium"));
			check(tint(session, standing[0]) == Painting.UNPAINTED, "a plain torch set where a calcium one was broken "
				+ "that tick is drawn " + hex(tint(session, standing[0])));
			check(tintedFaces(session.context(), standing[0]) == 0, "a plain torch gives faces of its colour layer");

			// Redstone thrown into fire: all of it burns, and the fire round it goes red.
			BlockPos[] fire = new BlockPos[2];
			ItemEntity[] thrown = new ItemEntity[2];
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				level.setBlock(standing[0], Blocks.AIR.defaultBlockState(), 3);
				fire[0] = at[0].offset(0, 0, 4);
				fire[1] = fire[0].east();
				for (BlockPos pos : fire) {
					level.setBlock(pos.below(), Blocks.NETHERRACK.defaultBlockState(), 3);
					level.setBlock(pos, Blocks.FIRE.defaultBlockState(), 3);
				}
				thrown[0] = drop(level, fire[0], new ItemStack(Items.REDSTONE, 2));
			});
			session.waitTicks(10);
			session.onServer(server -> check(thrown[0].isRemoved(), "redstone thrown into fire did not burn"));
			check(tint(session, fire[0]) == Additive.STRONTIUM.argb, "fire with redstone in it is drawn " + hex(tint(session, fire[0])));
			check(faces(session.context(), fire[0], 1) == 0, "fire with redstone in it still gives vanilla's flame");
			check(tint(session, fire[1]) == Additive.STRONTIUM.argb, "fire beside it is drawn " + hex(tint(session, fire[1])));

			// A burning block's fire dies and lights again, here and a step over. In reach of the
			// redstone, while it lasts, the new fire is red too; three blocks past its reach, plain.
			BlockPos[] relit = new BlockPos[2];
			session.onServer(server -> server.overworld().setBlock(fire[0], Blocks.AIR.defaultBlockState(), 3));
			session.waitTicks(15);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				relit[0] = fire[0].north();
				relit[1] = fire[0].west(5);
				for (BlockPos pos : relit) level.setBlock(pos.below(), Blocks.NETHERRACK.defaultBlockState(), 3);
				level.setBlock(fire[0], Blocks.FIRE.defaultBlockState(), 3);
				for (BlockPos pos : relit) level.setBlock(pos, Blocks.FIRE.defaultBlockState(), 3);
			});
			session.waitTicks(15);
			check(tint(session, fire[0]) == Additive.STRONTIUM.argb, "fire lit again where red fire went out is drawn "
				+ hex(tint(session, fire[0])));
			check(tint(session, relit[0]) == Additive.STRONTIUM.argb, "fire lit beside it, in reach of the redstone, is drawn "
				+ hex(tint(session, relit[0])));
			check(tint(session, relit[1]) == Painting.UNPAINTED, "fire lit out of the redstone's reach is drawn "
				+ hex(tint(session, relit[1])));
			session.onServer(server -> {
				for (BlockPos pos : relit) server.overworld().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			});

			// The red fire beside it burns out and a sulfur torch is set where it was, in one tick:
			// the fire letting go of the spot must not take the torch's colour with it.
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				level.setBlock(fire[1], Blocks.TORCH.defaultBlockState(), 3);
				Torches.lit(level, fire[1], Additive.SULFUR);
			});
			session.waitTicks(25);
			check(tint(session, fire[1]) == Additive.SULFUR.argb, "a sulfur torch set where red fire burnt out is drawn "
				+ hex(tint(session, fire[1])));

			// Bone meal thrown onto a lit campfire: one is taken, the rest lie there.
			BlockPos[] campfire = new BlockPos[1];
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				for (BlockPos pos : fire) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
				campfire[0] = fire[0].offset(0, 0, 3);
				level.setBlock(campfire[0], Blocks.CAMPFIRE.defaultBlockState(), 3);
				thrown[1] = drop(level, campfire[0], new ItemStack(Items.BONE_MEAL, 3));
			});
			session.waitTicks(20);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Campfires.at(level, campfire[0]).orElse(null) == Additive.CALCIUM, "bone meal thrown on a campfire did not take");
				check(thrown[1].isAlive() && thrown[1].getItem().getCount() == 2,
					"a campfire took " + (3 - thrown[1].getItem().getCount()) + " of 3 bone meal thrown on it");
				thrown[1].discard();
				thrown[1] = drop(level, campfire[0], new ItemStack(Items.POTATO, 2));
			});
			session.waitTicks(20);
			session.onServer(server -> {
				check(Campfires.at(server.overworld(), campfire[0]).orElse(null) == Additive.POTASSIUM, "a potato thrown on a campfire did not turn it lilac");
				check(thrown[1].isAlive() && thrown[1].getItem().getCount() == 1, "a campfire did not take one of 2 potatoes thrown on it");
				thrown[1].discard();
			});
		});
	}

	private static ItemStack use(ServerPlayer player, BlockPos pos, Direction face, Item item, int count) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, count));
		Vec3 click = Vec3.atCenterOf(pos).relative(face, 0.5);
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
			new BlockHitResult(click, face, pos, false));
		return player.getMainHandItem();
	}

	private static ItemStack crafted(MinecraftServer server, Item chem) {
		CraftingInput input = CraftingInput.of(1, 3, List.of(new ItemStack(chem), new ItemStack(Items.COAL), new ItemStack(Items.STICK)));
		return server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, server.overworld())
			.map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
	}

	private static ItemEntity drop(ServerLevel level, BlockPos pos, ItemStack stack) {
		ItemEntity item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, stack, 0, 0, 0);
		level.addFreshEntity(item);
		return item;
	}

	/** The colour the client would draw the flame layer at this spot in. */
	static int tint(Smoke.Session session, BlockPos pos) {
		return tint(session.context(), pos);
	}

	static int tint(ClientGameTestContext context, BlockPos pos) {
		return context.computeOnClient(client -> {
			BlockState state = client.level.getBlockState(pos);
			var source = client.getBlockColors().getTintSource(state, 0);
			if (source == null) throw new AssertionError("the client draws no tint on " + state + " at " + pos);
			return source.colorInWorld(state, client.level, pos);
		});
	}

	/**
	 * How many faces of a tint index the block's model gives at this spot, through the renderer API
	 * that Sodium draws by too: 0 is the colour layer, 1 vanilla's flame, the unpainted look.
	 */
	static int faces(ClientGameTestContext context, BlockPos pos, int tintIndex) {
		return context.computeOnClient(client -> {
			BlockState state = client.level.getBlockState(pos);
			MutableMesh mesh = Renderer.get().mutableMesh();
			client.getModelManager().getBlockStateModelSet().get(state)
				.emitQuads(mesh.emitter(), client.level, pos, state, RandomSource.create(42L), side -> false);
			int[] count = {0};
			mesh.forEach(quad -> { if (quad.tintIndex() == tintIndex) count[0]++; });
			return count[0];
		});
	}

	static int tintedFaces(ClientGameTestContext context, BlockPos pos) {
		return faces(context, pos, 0);
	}

	/**
	 * The sprite and colour of a flame particle made as the block here gives off its own: inside
	 * Pandorical's emit hook, as ClientLevel's animate tick runs it. Reached by reflection, since a
	 * mod's tests compile without Pandorical's client classes.
	 */
	private static String flameAt(net.minecraft.client.Minecraft client, BlockPos pos) {
		try {
			Class<?> store = Class.forName("justfatlard.pandorical.client.renderer.PositionalTintStore");
			BlockState state = client.level.getBlockState(pos);
			store.getMethod("emitFrom", BlockState.class, BlockPos.class).invoke(null, state, pos);
			net.minecraft.client.particle.Particle particle;
			try {
				particle = client.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.FLAME,
					pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 0, 0, 0);
			} finally {
				store.getMethod("doneEmitting").invoke(null);
			}
			Class<?> quad = net.minecraft.client.particle.SingleQuadParticle.class;
			var sprite = (net.minecraft.client.renderer.texture.TextureAtlasSprite) field(quad, "sprite").get(particle);
			int rgb = 0;
			for (String channel : new String[] {"rCol", "gCol", "bCol"}) {
				rgb = rgb << 8 | Math.round(field(quad, channel).getFloat(particle) * 255);
			}
			particle.remove();
			return sprite.contents().name() + " " + String.format("%06X", rgb);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not look at a flame particle", e);
		}
	}

	private static java.lang.reflect.Field field(Class<?> owner, String name) throws NoSuchFieldException {
		java.lang.reflect.Field field = owner.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static String names(List<ItemEntity> items) {
		return items.stream().map(e -> e.getItem().toString()).toList().toString();
	}

	private static String hex(int argb) {
		return String.format("%08X", argb);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}
}
