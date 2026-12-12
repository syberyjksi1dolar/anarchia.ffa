package com.example.mymod;

import java.util.List;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * Paczki (zestawy): /zestaw [nazwa] otwiera GUI skrzyni z zawartością paczki.
 * Paczka Dolara: dolarowy set (zbroja dolara + miecz + kilof).
 * Klik w przedmiot daje ten przedmiot, klik w skrzynię "Odbierz całą paczkę" daje wszystko. Tylko administrator.
 */
public final class ZestawyManager {
	private static final int INFO = 4;
	private static final int[] COSTUME = {10, 11, 12, 13};
	private static final int[] ARMOR = {19, 20, 21, 22};
	private static final int SWORD = 24, PICK = 25, KEYS = 31, ALL = 35;
	private static final List<String> NAMES = List.of("dolara");

	private ZestawyManager() {
	}

	private static ItemStack named(Item item, int count, String name, ChatFormatting color, String... lore) {
		ItemStack s = new ItemStack(item, count);
		s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(color, ChatFormatting.BOLD));
		s.set(DataComponents.LORE, new ItemLore(java.util.Arrays.stream(lore).map(l -> (Component) Component.literal(l).withStyle(ChatFormatting.GRAY)).toList()));
		return s;
	}

	private static void fill(SimpleContainer box, RegistryAccess ra) {
		box.clearContent();
		box.setItem(INFO, named(Items.CHEST, 1, "Paczka Dolara", ChatFormatting.GOLD, "Dolarowy set: zbroja dolara,", "netherytowy miecz i kilof.", "Kliknij przedmiot, aby go wziąć."));
		Item[] armor = {ModItems.ZBROJA_DOLARA_HELM, ModItems.ZBROJA_DOLARA_KLATA, ModItems.ZBROJA_DOLARA_SPODNIE, ModItems.ZBROJA_DOLARA_BUTY};
		for (int i = 0; i < 4; i++) {
			box.setItem(ARMOR[i], Crates.enchanted(ra, armor[i], Enchantments.UNBREAKING, 10, Enchantments.PROTECTION, 10));
		}
		box.setItem(SWORD, Crates.enchanted(ra, Items.NETHERITE_SWORD, Enchantments.FIRE_ASPECT, 3, Enchantments.UNBREAKING, 10, Enchantments.SHARPNESS, 7));
		box.setItem(PICK, Crates.enchanted(ra, Items.NETHERITE_PICKAXE, Enchantments.EFFICIENCY, 10, Enchantments.UNBREAKING, 10));
		box.setItem(ALL, named(Items.ENDER_CHEST, 1, "Odbierz całą paczkę", ChatFormatting.GREEN, "Cały dolarowy set naraz."));
	}

	private static void give(ServerPlayer p, ItemStack s) {
		if (!p.getInventory().add(s)) p.drop(s, false);
	}

	private static void open(ServerPlayer sp) {
		SimpleContainer box = new SimpleContainer(36);
		RegistryAccess ra = sp.level().registryAccess();
		fill(box, ra);
		sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new RangiMenu(id, inv, box, 4, (pl, slot) -> {
			if (slot == INFO) return;
			if (slot == ALL) {
				for (int i = 0; i < box.getContainerSize(); i++) {
					if (i != INFO && i != ALL && !box.getItem(i).isEmpty()) give(pl, box.getItem(i).copy());
				}
				pl.sendSystemMessage(Component.literal("📦 Odebrano całą Paczkę Dolara!"), false);
				return;
			}
			ItemStack st = box.getItem(slot);
			if (!st.isEmpty()) give(pl, st.copy());
		}), Component.literal("Paczka Dolara")));
	}

	public static void initialize() {
		CommandRegistrationCallback.EVENT.register((d, reg, env) -> {
			d.register(Commands.literal("zestaw").executes(ctx -> {
				ctx.getSource().sendSystemMessage(Component.literal("Dostępne zestawy: " + String.join(", ", NAMES) + ". Użyj /zestaw [nazwa]"));
				return Command.SINGLE_SUCCESS;
			}).then(Commands.argument("nazwa", StringArgumentType.greedyString())
					.suggests((c, b) -> {
						for (String n : NAMES) if (n.startsWith(b.getRemainingLowerCase())) b.suggest(n);
						return b.buildFuture();
					})
					.executes(ctx -> {
						ServerPlayer p = ctx.getSource().getPlayerOrException();
						String n = StringArgumentType.getString(ctx, "nazwa").trim().toLowerCase();
						if (!RangiManager.isAdminPlayer(p)) {
							ctx.getSource().sendFailure(Component.literal("Tylko administrator może otwierać zestawy."));
							return 0;
						}
						if (!(n.equals("dolara") || n.equals("dolar") || n.equals("paczka dolara") || n.equals("paczkadolara"))) {
							ctx.getSource().sendFailure(Component.literal("Nie ma takiego zestawu. Dostępne: " + String.join(", ", NAMES)));
							return 0;
						}
						open(p);
						return Command.SINGLE_SUCCESS;
					})));
		});
	}
}
