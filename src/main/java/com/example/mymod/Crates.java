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
		for (Item p : new Item[] { Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS }) {
			epic.add(custom(ra -> enchanted(ra, p, Enchantments.UNBREAKING, 3, Enchantments.PROTECTION, 3)));
		}
		for (Item p : new Item[] { Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS }) {
			epic.add(custom(ra -> enchanted(ra, p, Enchantments.UNBREAKING, 5, Enchantments.PROTECTION, 5)));
		}
		epic.add(simple(Items.TOTEM_OF_UNDYING, 1));
		epic.add(custom(ra -> enchanted(ra, Items.NETHERITE_SWORD, Enchantments.FIRE_ASPECT, 3, Enchantments.UNBREAKING, 10,
				Enchantments.SHARPNESS, 7)));
		epic.add(custom(ra -> enchanted(ra, Items.NETHERITE_PICKAXE, Enchantments.EFFICIENCY, 10, Enchantments.UNBREAKING, 10)));
		epic.add(simple(Items.GOLDEN_APPLE, 64));
		epic.add(simple(Items.ENCHANTED_GOLDEN_APPLE, 4));
		epic.add(simple(Items.ENDER_PEARL, 16));
		epic.add(simple(Items.OBSIDIAN, 64));
		epic.add(custom(ra -> PotionContents.createItemStack(Items.POTION, Potions.LONG_FIRE_RESISTANCE)));
		epic.add(simple(Items.COBWEB, 64));
		epic.add(simple(ModItems.BOMBA_MAKSIMA, 2));
		epic.add(simple(ModItems.TURBO_TRAP, 1));
		epic.add(simple(ModItems.KREW_WAMPIRA, 1));
		epic.add(simple(Items.FIREWORK_ROCKET, 64));
		epic.add(simple(Items.WIND_CHARGE, 32));
		epic.add(simple(Items.ARROW, 32));
		epic.add(custom(ra -> enchanted(ra, Items.BOW, Enchantments.FLAME, 1, Enchantments.POWER, 5, Enchantments.UNBREAKING, 3)));
		epic.add(simple(Items.NETHERITE_INGOT, 4));
		epic.add(simple(Items.MACE, 1));
		add("epicka", "Epicka Skrzynia", ModItems.KLUCZ_EPICKA, epic);
		// ---------- ANARCHICZNA (równe szanse) - według screena od właściciela ----------
		List<Entry> anar = new ArrayList<>();
		for (Item p : new Item[] { ModItems.ANARCHICZNA_ZBROJA_2_HELM, ModItems.ANARCHICZNA_ZBROJA_2_KLATA,
				ModItems.ANARCHICZNA_ZBROJA_2_SPODNIE, ModItems.ANARCHICZNA_ZBROJA_2_BUTY }) {
			anar.add(custom(ra -> enchanted(ra, p, Enchantments.UNBREAKING, 10, Enchantments.PROTECTION, 10)));
		}
		anar.add(custom(ra -> enchanted(ra, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 6, Enchantments.FIRE_ASPECT, 2)));
		anar.add(custom(ra -> enchanted(ra, Items.NETHERITE_PICKAXE, Enchantments.FORTUNE, 5, Enchantments.EFFICIENCY, 10,
				Enchantments.UNBREAKING, 10)));
		anar.add(custom(ra -> enchanted(ra, Items.BOW, Enchantments.POWER, 5, Enchantments.UNBREAKING, 3, Enchantments.FLAME, 1))); // enchanty łuku: moja propozycja
		anar.add(custom(ra -> enchanted(ra, Items.TRIDENT, Enchantments.RIPTIDE, 3, Enchantments.UNBREAKING, 3)));
		anar.add(simple(ModItems.KLUCZ_EPICKA, 2));
		anar.add(simple(ModItems.KSIEGA_ZATRUCIE, 1));
		anar.add(simple(ModItems.KSIEGA_NIEPODPALENIE, 1));
		anar.add(simple(ModItems.KSIEGA_POSPIECH, 1));
		anar.add(simple(ModItems.KSIEGA_REGENERACJI, 1));
		anar.add(simple(ModItems.KSIEGA_SZYBKOSC, 1));
		anar.add(simple(ModItems.KSIEGA_SPOWOLNIENIE, 1));
		anar.add(simple(ModItems.RANGA_SVIP_30, 1));
		anar.add(simple(ModItems.RANGA_GVIP_30, 1));
		anar.add(simple(Items.BEDROCK, 1)); // zielony blok na screenie - zgadłem: bedrock
		anar.add(simple(ModItems.SERCE_ZYCIA, 5));
		anar.add(simple(ModItems.SERCE_ZYCIA, 4));
		anar.add(simple(Items.ENCHANTED_GOLDEN_APPLE, 8));
		anar.add(simple(Items.GOLDEN_APPLE, 2));
		anar.add(simple(Items.ENDER_PEARL, 4));
		anar.add(simple(ModItems.ZMIANKI, 3));
		anar.add(simple(ModItems.ZMIANKI, 6));
		anar.add(simple(ModItems.BOMBA_MAKSIMA, 2));
		anar.add(simple(Items.FIREWORK_ROCKET, 16));
		anar.add(simple(Items.SNOWBALL, 12));
		anar.add(simple(Items.MACE, 1));
		add("anarchiczna", "Anarchiczna Skrzynia", ModItems.KLUCZ_ANARCHICZNA, anar);
		// Pety i kostiumy, które już są w modzie (równe szanse).
		List<Entry> pets = new ArrayList<>();
		pets.add(simple(Items.BONE, 1)); // tymczasowo: miejsce na nowe pety (Pet Drakula i Pet Bałwanek usunięte)
		add("pety", "Skrzynia Petów", ModItems.KLUCZ_PETY, pets);
	}
}
