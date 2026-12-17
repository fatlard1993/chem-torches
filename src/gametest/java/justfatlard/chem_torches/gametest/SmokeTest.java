package justfatlard.chem_torches.gametest;

import justfatlard.chem_torches.ChemTorches;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** This mod loads, its campfire model and flame reach the client, and a world comes up with it. */
public final class SmokeTest implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, ChemTorches.MOD_ID);
	}
}
