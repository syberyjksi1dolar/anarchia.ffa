package com.example.mymod;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.mojang.serialization.JsonOps;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/**
 * Rozszerzenia Ender Chesta: każdy przedmiot dodaje 9 miejsc (maksymalnie 3 rozszerzenia = 54 miejsca).
 * Pierwsze 27 miejsc to zwykły ender chest gracza, kolejne trzymamy w pliku config/anarchia_ffa_enderchest.json.
 */
public final class EnderChestManager {
	public static final int MAX_UPGRADES = 3;
	private static final int BASE = 27;

	private static final class Data {
		int upgrades = 0;
		List<String> items = new ArrayList<>();
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Map<String, Data> DATA = new HashMap<>();
	private static final Map<UUID, NonNullList<ItemStack>> EXTRA = new HashMap<>();
	private static MinecraftServer server;
	private static boolean dirty = false;

	private EnderChestManager() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("anarchia_ffa_enderchest.json");
	}

	private static RegistryOps<JsonElement> ops() {
		return RegistryOps.create(JsonOps.INSTANCE, server.registryAccess());
	}

	private static void load() {
		DATA.clear();
		EXTRA.clear();
		try {
			if (Files.exists(file())) {
				Type type = new TypeToken<Map<String, Data>>() {
				}.getType();
				Map<String, Data> read = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8), type);
				if (read != null) {
					DATA.putAll(read);
				}
			}
		} catch (IOException | RuntimeException e) {
			MyMod.LOGGER.warn("Nie udało się wczytać rozszerzeń Ender Chesta: {}", e.toString());
		}
	}

	private static void save() {
		if (server == null) {
			return;
		}
		try {
			for (Map.Entry<UUID, NonNullList<ItemStack>> e : EXTRA.entrySet()) {
				Data d = DATA.computeIfAbsent(e.getKey().toString(), k -> new Data());
				d.items = new ArrayList<>();
				for (ItemStack s : e.getValue()) {
					JsonElement je = ItemStack.OPTIONAL_CODEC.encodeStart(ops(), s).result().orElse(null);
					d.items.add(je == null ? "{}" : je.toString());
				}
			}
			Files.writeString(file(), GSON.toJson(DATA), StandardCharsets.UTF_8);
			dirty = false;
		} catch (IOException | RuntimeException e) {
			MyMod.LOGGER.warn("Nie udało się zapisać rozszerzeń Ender Chesta: {}", e.toString());
		}
	}

	private static Data data(Player p) {
		return DATA.computeIfAbsent(p.getUUID().toString(), k -> new Data());
	}

	public static int upgrades(Player p) {
		return Math.min(MAX_UPGRADES, data(p).upgrades);
	}

	private static NonNullList<ItemStack> extra(Player p) {
		return EXTRA.computeIfAbsent(p.getUUID(), id -> {
			NonNullList<ItemStack> list = NonNullList.withSize(MAX_UPGRADES * 9, ItemStack.EMPTY);
			List<String> saved = data(p).items;
			for (int i = 0; i < list.size() && i < saved.size(); i++) {
				try {
					ItemStack s = ItemStack.OPTIONAL_CODEC.parse(ops(), JsonParser.parseString(saved.get(i))).result()
							.orElse(ItemStack.EMPTY);
					list.set(i, s);
				} catch (RuntimeException ex) {
					list.set(i, ItemStack.EMPTY);
				}
			}
			return list;
		});
	}

	/** Dodaje jedno rozszerzenie; false, jeśli gracz ma już maksimum. */
	public static boolean addUpgrade(Player p) {
		if (data(p).upgrades >= MAX_UPGRADES) {
			return false;
		}
		extra(p);
		data(p).upgrades++;
		dirty = true;
		save();
		return true;
	}

	/** Widok: 27 miejsc ender chesta gracza + dodatkowe miejsca z rozszerzeń. */
	private static final class View implements Container {
		private final Container ender;
		private final NonNullList<ItemStack> extra;
		private final int size;

		View(Container ender, NonNullList<ItemStack> extra, int upgrades) {
			this.ender = ender;
			this.extra = extra;
			this.size = BASE + upgrades * 9;
		}

		@Override public int getContainerSize() { return size; }

		@Override
		public boolean isEmpty() {
			for (int i = 0; i < size; i++) {
				if (!getItem(i).isEmpty()) {
					return false;
				}
			}
			return true;
		}

		@Override public ItemStack getItem(int i) { return i < BASE ? ender.getItem(i) : extra.get(i - BASE); }

		@Override
		public ItemStack removeItem(int i, int n) {
			if (i < BASE) {
				return ender.removeItem(i, n);
			}
			ItemStack s = extra.get(i - BASE);
			if (s.isEmpty() || n <= 0) {
				return ItemStack.EMPTY;
			}
			ItemStack out = s.split(n);
			setChanged();
			return out;
		}

		@Override
		public ItemStack removeItemNoUpdate(int i) {
			if (i < BASE) {
				return ender.removeItemNoUpdate(i);
			}
			ItemStack s = extra.get(i - BASE);
			extra.set(i - BASE, ItemStack.EMPTY);
			return s;
		}

		@Override
		public void setItem(int i, ItemStack s) {
			if (i < BASE) {
				ender.setItem(i, s);
			} else {
				extra.set(i - BASE, s);
				setChanged();
			}
		}

		@Override
		public void setChanged() {
			ender.setChanged();
			dirty = true;
		}

		@Override public boolean stillValid(Player p) { return true; }

		@Override public void clearContent() { /* nie czyścimy ender chesta */ }
	}

	private static MenuType<?> typeFor(int rows) {
		return switch (rows) {
			case 4 -> MenuType.GENERIC_9x4;
			case 5 -> MenuType.GENERIC_9x5;
			case 6 -> MenuType.GENERIC_9x6;
			default -> MenuType.GENERIC_9x3;
		};
	}

	private static final class EnderMenu extends ChestMenu {
		EnderMenu(MenuType<?> type, int id, net.minecraft.world.entity.player.Inventory inv, View view, int rows) {
			super(type, id, inv, view, rows);
		}

		@Override
		public void removed(Player player) {
			super.removed(player);
			if (dirty) {
				save();
			}
		}
	}

	public static void initialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			server = s;
			load();
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
			if (dirty) {
				save();
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (dirty && s.getTickCount() % 200 == 0) {
				save();
			}
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer sp) || sp.isShiftKeyDown()
					|| !level.getBlockState(hit.getBlockPos()).is(Blocks.ENDER_CHEST)) {
				return InteractionResult.PASS;
			}
			int up = upgrades(sp);
			if (up <= 0 || server == null) {
				return InteractionResult.PASS;
			}
			int rows = 3 + up;
			View view = new View(sp.getEnderChestInventory(), extra(sp), up);
			sp.openMenu(new SimpleMenuProvider((id, inv, pl) -> new EnderMenu(typeFor(rows), id, inv, view, rows),
					Component.literal("Ender Chest (" + (rows * 9) + " miejsc)")));
			return InteractionResult.SUCCESS;
		});
	}
}
