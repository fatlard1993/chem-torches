package justfatlard.chem_torches;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.chem_torches.integration.TorchTips;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

public class ChemTorches implements ModInitializer {
	public static final String MOD_ID = "chem-torches-justfatlard";

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		// Sends vanilla's campfire, torch and fire models with a colour layer added, the grey flames
		// the layer wears, and the coloured torches' sprites. generate_assets.py makes them all.
		PandoricalApi.content().registerModAssets(MOD_ID);
		Painting.register();
		Campfires.register();
		Torches.register();
		Fires.register();
		// Guarded: TorchTips names Block Tip's types, so it is not loaded without that mod.
		if (FabricLoader.getInstance().isModLoaded("block-tip")) TorchTips.register();
	}
}
