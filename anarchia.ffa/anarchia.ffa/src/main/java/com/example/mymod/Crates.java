package com.example.mymod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** Definicje wszystkich skrzyń: nazwa, klucz i lista nagród (równe szanse dla każdej pozycji). */
public final class Crates {
	/** Jedna pozycja puli: co dostajesz (może być kilka przedmiotów) i ikona w podglądzie. */
	public record Entry(Function<RegistryAccess, List<ItemStack>> give, Function<RegistryAccess, ItemStack> icon) {
	}

	public record Crate(String id, String name, Item key, List<Entry> entries) {
	}

	private static final Map<String, Crate> CRATES = new LinkedHashMap<>();

	private Crates() {
	}

	public static Crate get(String id) {
		return CRATES.get(id);
	}

	public static Iterable<Crate> all() {
		return CRATES.values();
	}

	// ---------- pomocnicze ----------
	private static ItemStack ench(RegistryAccess ra, ItemStack stack, ResourceKey<Enchantment> key, int level) {
		var holder = ra.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
		stack.enchant(holder, level);
		return stack;
	}

	private static Entry simple(Item item, int count) {
		return new Entry(ra -> List.of(new ItemStack(item, count)), ra -> new ItemStack(item, count));
	}

	private static Entry custom(Function<RegistryAccess, ItemStack> make) {
		return new Entry(ra -> List.of(make.apply(ra)), make);
	}

	static ItemStack enchanted(RegistryAccess ra, Item item, Object... pairs) {
		ItemStack s = new ItemStack(item);
		for (int i = 0; i + 1 < pairs.length; i += 2) {
			@SuppressWarnings("unchecked")
			ResourceKey<Enchantment> key = (ResourceKey<Enchantment>) pairs[i];
			ench(ra, s, key, (Integer) pairs[i + 1]);
		}
		return s;
	}

	private static ItemStack named(ItemStack s, String name, String model) {
		s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(st -> st.withItalic(false)));
		s.set(DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.fromNamespaceAndPath(MyMod.MOD_ID, model));
		return s;
	}

	/** Ana Miecz: netherytowy miecz, Ostrość 6, Zaklęty Ogień 2 (model mymod:ana_miecz pod własną teksturę). */
	static ItemStack anaMiecz(RegistryAccess ra) {
		return named(enchanted(ra, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 6, Enchantments.FIRE_ASPECT, 2), "Ana Miecz", "ana_miecz");
	}

	/** Ana Łuk: Moc 6, Płomień 1, Uderzenie 3, Niezniszczalność 5. */
	static ItemStack anaLuk(RegistryAccess ra) {
		return named(enchanted(ra, Items.BOW, Enchantments.POWER, 6, Enchantments.FLAME, 1, Enchantments.PUNCH, 3,
				Enchantments.UNBREAKING, 5), "Ana Łuk", "ana_luk");
	}

	private static ItemStack armor(RegistryAccess ra, Item piece) {
		ItemStack s = new ItemStack(piece);
		ench(ra, s, Enchantments.UNBREAKING, 1);
		ench(ra, s, Enchantments.PROTECTION, 2);
		return s;
	}

	private static ItemStack tool(RegistryAccess ra, Item item) {
		ItemStack s = new ItemStack(item);
		ench(ra, s, Enchantments.UNBREAKING, 2);
		ench(ra, s, Enchantments.EFFICIENCY, 3);
		return s;
	}

	/** Złowieszczy sztandar (Raid.getOminousBannerInstance przez refleksję; w razie braku - biały sztandar z nazwą). */
	private static ItemStack ominousBanner(RegistryAccess ra, int count) {
		ItemStack s = null;
		try {
			Class<?> raid = Class.forName("net.minecraft.world.entity.raid.Raid");
			for (var m : raid.getMethods()) {
				if (m.getName().equals("getOminousBannerInstance") && m.getParameterCount() == 1
						&& java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
					Object r = m.invoke(null, ra.lookupOrThrow(Registries.BANNER_PATTERN));
					if (r instanceof ItemStack is) {
						s = is.copy();
					}
					break;
				}
			}
		} catch (Throwable t) {
			// użyjemy zwykłego sztandaru
		}
		if (s == null) {
			s = new ItemStack(Items.WHITE_BANNER);
			s.set(DataComponents.CUSTOM_NAME, Component.literal("Złowieszczy sztandar"));
		}
		s.setCount(count);
		return s;
	}

	private static void add(String id, String name, Item key, List<Entry> entries) {
		CRATES.put(id, new Crate(id, name, key, entries));
	}

	static {
		// ---------- RZADKA (równe szanse) - według screena od właściciela ----------
		List<Entry> rare = new ArrayList<>();
		rare.add(custom(ra -> enchanted(ra, Items.DIAMOND_HELMET, Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3,
				Enchantments.RESPIRATION, 3, Enchantments.AQUA_AFFINITY, 1)));
		rare.add(custom(ra -> enchanted(ra, Items.DIAMOND_CHESTPLATE, Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3)));
		rare.add(custom(ra -> enchanted(ra, Items.DIAMOND_LEGGINGS, Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3)));
		rare.add(custom(ra -> enchanted(ra, Items.DIAMOND_BOOTS, Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3,
				Enchantments.FEATHER_FALLING, 3)));
		rare.add(custom(ra -> enchanted(ra, Items.DIAMOND_SWORD, Enchantments.KNOCKBACK, 2, Enchantments.UNBREAKING, 3)));
		rare.add(custom(ra -> enchanted(ra, Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 5, Enchantments.FIRE_ASPECT, 2,
				Enchantments.UNBREAKING, 3)));
		rare.add(custom(ra -> enchanted(ra, Items.DIAMOND_PICKAXE, Enchantments.FORTUNE, 3, Enchantments.EFFICIENCY, 5,
				Enchantments.UNBREAKING, 3)));
		rare.add(simple(ModItems.KLUCZ_EPICKA, 1));
		rare.add(simple(ModItems.KLUCZ_PETY, 1));
		rare.add(simple(Items.SHULKER_BOX, 1)); // fioletowy blok na screenie - zgadłem: skrzynia shulkera
		rare.add(simple(ModItems.ZMIANKI, 2));
		rare.add(simple(ModItems.ZMIANKI, 2));
		rare.add(simple(ModItems.SERCE_ZYCIA, 2));
		rare.add(simple(Items.EMERALD, 64));
		rare.add(simple(Items.DIAMOND, 64));
		rare.add(simple(Items.OBSIDIAN, 64));
		rare.add(simple(Items.ENCHANTING_TABLE, 1)); // czarno-czerwony blok z diamentami
		rare.add(simple(Items.BOOKSHELF, 16));
		rare.add(simple(Items.ENCHANTED_GOLDEN_APPLE, 1));
		rare.add(simple(Items.GOLDEN_APPLE, 6));
		rare.add(simple(Items.ENDER_PEARL, 1));
		rare.add(simple(ModItems.RANGA_VIP_30, 1));
		rare.add(simple(Items.FIREWORK_ROCKET, 6));
		add("rzadka", "Rzadka Skrzynia", ModItems.KLUCZ_RZADKA, rare);

		// ---------- Pozostałe skrzynie: nagrody czekają na listę od właściciela ----------
		// ---------- EPICKA (równe szanse) - według screena od właściciela ----------
		List<Entry> epic = new ArrayList<>();
		epic.add(simple(ModItems.ANARCHICZNA_ZBROJA_2_HELM, 1));
		epic.add(simple(ModItems.ANARCHICZNA_ZBROJA_2_KLATA, 1));
		epic.add(simple(ModItems.ANARCHICZNA_ZBROJA_2_SPODNIE, 1));
		epic.add(simple(ModItems.ANARCHICZNA_ZBROJA_2_BUTY, 1));
		epic.add(custom(Crates::anaMiecz));
		epic.add(custom(ra -> enchanted(ra, ModItems.ANARCHICZNY_KILOF, Enchantments.FORTUNE, 5, Enchantments.EFFICIENCY, 10,
				Enchantments.UNBREAKING, 10)));
		epic.add(custom(Crates::anaLuk));
		epic.add(custom(ra -> enchanted(ra, Items.TRIDENT, Enchantments.RIPTIDE, 3, Enchantments.UNBREAKING, 3)));
		epic.add(simple(ModItems.KLUCZ_EPICKA, 2));
		epic.add(simple(ModItems.KSIEGA_ZATRUCIE, 1));
		epic.add(simple(ModItems.KSIEGA_NIEPODPALENIE, 1));
		epic.add(simple(ModItems.KSIEGA_POSPIECH, 1));
		epic.add(simple(ModItems.KSIEGA_REGENERACJI, 1));
		epic.add(simple(ModItems.KSIEGA_SZYBKOSC, 1));
		epic.add(simple(ModItems.KSIEGA_SPOWOLNIENIE, 1));
		epic.add(simple(ModItems.RANGA_SVIP_30, 1));
		epic.add(simple(ModItems.RANGA_GVIP_30, 1));
		epic.add(simple(Items.BEDROCK, 1));
		epic.add(simple(ModItems.SERCE_ZYCIA, 5));
		epic.add(simple(ModItems.SERCE_ZYCIA, 4));
		epic.add(simple(Items.ENCHANTED_GOLDEN_APPLE, 2));
		epic.add(simple(Items.GOLDEN_APPLE, 8));
		epic.add(simple(Items.TOTEM_OF_UNDYING, 1));
		epic.add(simple(Items.ENDER_PEARL, 4));
		epic.add(simple(ModItems.ZMIANKI, 3));
		epic.add(simple(ModItems.ZMIANKI, 6));
		epic.add(simple(Items.CHORUS_FRUIT, 2));
		epic.add(simple(Items.FIREWORK_ROCKET, 16));
		epic.add(simple(Items.WIND_CHARGE, 12));
		epic.add(simple(Items.MACE, 1));
		add("epicka", "Epicka Skrzynia", ModItems.KLUCZ_EPICKA, epic);
		// ---------- ANARCHICZNA (równe szanse) - według najnowszego screena od właściciela ----------
		List<Entry> anar = new ArrayList<>();
		anar.add(simple(ModItems.ZUPKA_WAMPIRA, 8));
		anar.add(simple(ModItems.ZUPKA_WAMPIRA, 4));
		anar.add(simple(ModItems.ANA_SET_2_HELM, 1));
		anar.add(simple(ModItems.ANA_SET_2_KLATA, 1));
		anar.add(simple(ModItems.ANA_SET_2_SPODNIE, 1));
		anar.add(simple(ModItems.ANA_SET_2_BUTY, 1));
		anar.add(simple(ModItems.ANARCHICZNA_ZBROJA_2_HELM, 1));
		anar.add(simple(ModItems.ANARCHICZNA_ZBROJA_2_KLATA, 1));
		anar.add(simple(ModItems.ANARCHICZNA_ZBROJA_2_SPODNIE, 1));
		anar.add(simple(ModItems.ANARCHICZNA_ZBROJA_2_BUTY, 1));
		anar.add(custom(Crates::anaMiecz));
		anar.add(custom(ra -> enchanted(ra, Items.NETHERITE_PICKAXE, Enchantments.FORTUNE, 5, Enchantments.EFFICIENCY, 10,
				Enchantments.UNBREAKING, 10)));
		anar.add(custom(ra -> enchanted(ra, Items.TRIDENT, Enchantments.RIPTIDE, 3, Enchantments.UNBREAKING, 3)));
		anar.add(simple(ModItems.KSIEGA_NIEPODPALENIE, 1));
		anar.add(simple(ModItems.KSIEGA_UNIK, 1));
		anar.add(simple(ModItems.KSIEGA_KRYTYCZNE, 1));
		anar.add(simple(ModItems.KSIEGA_WYTRZYMALOSC, 1));
		anar.add(simple(Items.ELYTRA, 1));
		anar.add(simple(Items.ENCHANTED_GOLDEN_APPLE, 8));
		anar.add(simple(Items.GOLDEN_APPLE, 64));
		anar.add(simple(ModItems.ZMIANKI, 32));
		anar.add(simple(ModItems.ZMIANKI, 16));
		anar.add(simple(ModItems.SERCE_ZYCIA, 32));
		anar.add(simple(Items.WIND_CHARGE, 64));
		anar.add(simple(ModItems.BOMBA_MAKSIMA, 4));
		anar.add(simple(ModItems.BOMBA_MAKSIMA, 8));
		anar.add(simple(ModItems.ENDER_ROZSZERZENIE, 1));
		anar.add(simple(ModItems.RANGA_GVIP_30, 1));
		anar.add(simple(ModItems.SMOCZY_MIECZ, 1));
		anar.add(simple(ModItems.PIEKIELNY_MIECZ, 1));
		add("anarchiczna", "Anarchiczna Skrzynia", ModItems.KLUCZ_ANARCHICZNA, anar);
		// Pety i kostiumy, które już są w modzie (równe szanse).
		List<Entry> pets = new ArrayList<>();
		pets.add(simple(ModItems.PET_ANIOLEK, 1));
		pets.add(simple(ModItems.PET_PUDZIANEK, 1));
		pets.add(simple(ModItems.PET_PEDZIWIATR, 1));
		pets.add(simple(ModItems.PET_PANCERNIK, 1));
		pets.add(simple(ModItems.PET_GLODOMOREK, 1));
		pets.add(simple(ModItems.PET_SKALNIACZEK, 1));
		pets.add(simple(ModItems.PET_BIZNESMENIK, 1));
		add("pety", "Skrzynia Petów", ModItems.KLUCZ_PETY, pets);
	}
}
