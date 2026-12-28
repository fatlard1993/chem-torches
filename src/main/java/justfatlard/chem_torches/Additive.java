package justfatlard.chem_torches;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What a campfire can be fed, and the colour its flame takes: the flame test, done with what a
 * player carries. Stored by name, so retuning a colour reaches fires already burning.
 */
public enum Additive implements StringRepresentable {
	SULFUR("sulfur", 0xFF3D7DFF, List.of(Items.SULFUR)),
	COPPER("copper", 0xFF3FE08A, List.of(Items.COPPER_INGOT, Items.RAW_COPPER, Items.COPPER_NUGGET)),
	POTASSIUM("potassium", 0xFFC58CFF, List.of(Items.POTATO, Items.POISONOUS_POTATO)),
	CALCIUM("calcium", 0xFFFF5A2E, List.of(Items.BONE_MEAL)),
	SODIUM("sodium", 0xFFFFD21F, List.of(Items.DRIED_KELP)),
	STRONTIUM("strontium", 0xFFE8132F, List.of(Items.REDSTONE));

	public static final Codec<Additive> CODEC = StringRepresentable.fromEnum(Additive::values);

	private final String name;
	public final int argb;
	public final List<Item> items;

	Additive(String name, int argb, List<Item> items) {
		this.name = name;
		this.argb = argb;
		this.items = items;
	}

	public static Optional<Additive> of(ItemStack stack) {
		for (Additive additive : values()) {
			if (additive.items.contains(stack.getItem())) return Optional.of(additive);
		}
		return Optional.empty();
	}

	@Override
	public String getSerializedName() {
		return this.name;
	}
}
