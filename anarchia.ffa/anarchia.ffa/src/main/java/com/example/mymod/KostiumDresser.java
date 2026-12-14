package com.example.mymod;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Kostiumy działają jak pety: założenie klaty kostiumu (prawy klik albo ręcznie w slot klaty) zabiera przedmiot z ekwipunku,
 * a kostium zostaje aktywny (stan zapisany w config/anarchia_ffa_kostiumy.json). Na ciele widać "duchy" części kostiumu
 * (oznaczone własną nazwą), które nie wypadają po śmierci i znikają, gdy tylko wyląduje poza slotami zbroi.
 * Zwykłą zbroję można założyć na każdą część (jest wtedy widoczna), a kostium dalej działa.
 * /zdejmijkostium zdejmuje kostium i oddaje klatę do ręki. Drugi kostium zastępuje pierwszy (stara klata wraca do ekwipunku).
 */
public final class KostiumDresser {
	private record Costume(String id, String name, Item chest, Item head, Item legs, Item feet) {
		boolean isPiece(ItemStack s) {
			return s.is(chest) || s.is(head) || s.is(legs) || s.is(feet);
		}

		Item pieceFor(EquipmentSlot slot) {
			return switch (slot) {
				case HEAD -> head;
				case CHEST -> chest;
				case LEGS -> legs;
				default -> feet;
			};
		}
	}

	private static final EquipmentSlot[] SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

	private static final List<Costume> COSTUMES = List.of(
			new Costume("mikolaj", "Mikołaj", ModItems.MIKOLAJ_KLATA, ModItems.MIKOLAJ_HELM, ModItems.MIKOLAJ_SPODNIE, ModItems.MIKOLAJ_BUTY),
			new Costume("walentynki", "Walentynki", ModItems.WALENTYNKI_KLATA, ModItems.WALENTYNKI_HELM, ModItems.WALENTYNKI_SPODNIE, ModItems.WALENTYNKI_BUTY),
			new Costume("mim", "Mim", ModItems.MIM_KLATA, ModItems.MIM_HELM, ModItems.MIM_SPODNIE, ModItems.MIM_BUTY),
			new Costume("pirat", "Pirat", ModItems.PIRAT_KLATA, ModItems.PIRAT_HELM, ModItems.PIRAT_SPODNIE, ModItems.PIRAT_BUTY),
			new Costume("pz", "Przeciwzakażeniowy", ModItems.PZ_KLATA, ModItems.PZ_HELM, ModItems.PZ_SPODNIE, ModItems.PZ_BUTY),
			new Costume("krolik", "Królik", ModItems.KROLIK_KLATA, ModItems.KROLIK_HELM, ModItems.KROLIK_SPODNIE, ModItems.KROLIK_BUTY),
			new Costume("urwis", "Urwis", ModItems.URWIS_KLATA, ModItems.URWIS_HELM, ModItems.URWIS_SPODNIE, ModItems.URWIS_BUTY),
			new Costume("nurek", "Nurek", ModItems.NUREK_KLATA, ModItems.NUREK_HELM, ModItems.NUREK_SPODNIE, ModItems.NUREK_BUTY),
			new Costume("wampir", "Wampir", ModItems.WAMPIR_KLATA, ModItems.WAMPIR_HELM, ModItems.WAMPIR_SPODNIE, ModItems.WAMPIR_BUTY),
			new Costume("kgrinch", "Grinch", ModItems.KGRINCH_KLATA, ModItems.KGRINCH_HELM, ModItems.KGRINCH_SPODNIE, ModItems.KGRINCH_BUTY));

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** Aktywny kostium gracza (kostium zdjęty z ekwipunku). */
	private static final Map<UUID, Costume> ACTIVE = new HashMap<>();

	private KostiumDresser() {
	}

	/** Czy gracz ma aktywny kostium z daną klatą. */
	public static boolean isActive(Player p, Item chestItem) {
		Costume c = ACTIVE.get(p.getUUID());
		return c != null && c.chest() == chestItem;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("anarchia_ffa_kostiumy.json");
	}

	private static Costume byId(String id) {
		for (Costume c : COSTUMES) {
			if (c.id().equals(id)) {
				return c;
			}
		}
		return null;
	}

	private static void load() {
		ACTIVE.clear();
		try {
			if (Files.exists(file())) {
				Type type = new TypeToken<Map<String, String>>() {
				}.getType();
				Map<String, String> read = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8), type);
				if (read != null) {
					for (Map.Entry<String, String> e : read.entrySet()) {
						Costume c = byId(e.getValue());
						if (c != null) {
							ACTIVE.put(UUID.fromString(e.getKey()), c);
						}
					}
				}
			}
		} catch (IOException | RuntimeException e) {
			MyMod.LOGGER.warn("Nie udało się wczytać kostiumów: {}", e.toString());
		}
	}

	private static void save() {
		try {
			Map<String, String> out = new HashMap<>();
			for (Map.Entry<UUID, Costume> e : ACTIVE.entrySet()) {
				out.put(e.getKey().toString(), e.getValue().id());
			}
			Files.writeString(file(), GSON.toJson(out), StandardCharsets.UTF_8);
		} catch (IOException | RuntimeException e) {
			MyMod.LOGGER.warn("Nie udało się zapisać kostiumów: {}", e.toString());
		}
	}

	/** "Duch" części kostiumu: zwykły przedmiot z własną nazwą (prawdziwe kostiumy nigdy jej nie mają). */
	private static ItemStack ghost(Item piece, Costume c) {
		ItemStack s = new ItemStack(piece);
		s.set(DataComponents.CUSTOM_NAME, Component.literal("Kostium " + c.name()).withStyle(st -> st.withItalic(false)));
		return s;
	}

	private static boolean isGhost(ItemStack s) {
		if (s.isEmpty() || s.get(DataComponents.CUSTOM_NAME) == null) {
			return false;
		}
		for (Costume c : COSTUMES) {
			if (c.isPiece(s)) {
				return true;
			}
		}
		return false;
	}

	private static Costume costumeOfChest(ItemStack s) {
		for (Costume c : COSTUMES) {
			if (s.is(c.chest())) {
				return c;
			}
		}
		return null;
	}

	private static boolean isAnyPiece(ItemStack s) {
		for (Costume c : COSTUMES) {
			if (c.isPiece(s)) {
				return true;
			}
		}
		return false;
	}

	private static void give(ServerPlayer p, ItemStack s) {
		if (!p.getInventory().add(s)) {
			p.drop(s, false);
		}
	}

	private static void activate(ServerPlayer p, Costume c) {
		Costume old = ACTIVE.get(p.getUUID());
		if (old != null && old != c) {
			give(p, new ItemStack(old.chest()));
			p.sendSystemMessage(Component.literal("Zamieniono kostium: " + old.name() + " -> " + c.name()
					+ ". Stara klata wróciła do ekwipunku.").withStyle(ChatFormatting.GREEN));
		} else if (old == null) {
			p.sendSystemMessage(Component.literal("Założono kostium: " + c.name() + ". Zdejmiesz go komendą /zdejmijkostium.")
					.withStyle(ChatFormatting.GREEN));
		}
		ACTIVE.put(p.getUUID(), c);
		save();
	}

	public static void initialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> load());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> save());

		// Śmierć: duchy kostiumu nie wypadają na ziemię (kostium wraca po odrodzeniu).
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer p) {
				for (EquipmentSlot slot : SLOTS) {
					if (isGhost(p.getItemBySlot(slot))) {
						p.setItemSlot(slot, ItemStack.EMPTY);
					}
				}
			}
			return true;
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				if (!p.isAlive()) {
					continue;
				}
				// 1) Prawdziwa klata kostiumu w slocie klaty = założenie kostiumu (item znika, kostium zostaje aktywny).
				ItemStack chestNow = p.getItemBySlot(EquipmentSlot.CHEST);
				if (!chestNow.isEmpty() && chestNow.get(DataComponents.CUSTOM_NAME) == null) {
					Costume c = costumeOfChest(chestNow);
					if (c != null) {
						p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
						activate(p, c);
					}
				}
				Costume active = ACTIVE.get(p.getUUID());

				// 2) Sloty zbroi: prawdziwe części kostiumu (głowa, spodnie, buty) znikają, duchy obcego kostiumu też.
				for (EquipmentSlot slot : SLOTS) {
					ItemStack cur = p.getItemBySlot(slot);
					if (cur.isEmpty() || !isAnyPiece(cur)) {
						continue;
					}
					boolean mine = active != null && isGhost(cur) && cur.is(active.pieceFor(slot));
					if (!mine) {
						p.setItemSlot(slot, ItemStack.EMPTY);
					}
				}

				// 3) Duchy i części kostiumów poza slotami zbroi (ekwipunek, kursor, druga ręka) są kasowane.
				for (int i = 0; i < 36; i++) {
					ItemStack s = p.getInventory().getItem(i);
					if (isGhost(s) || (isAnyPiece(s) && costumeOfChest(s) == null)) {
						p.getInventory().setItem(i, ItemStack.EMPTY);
					}
				}
				if (isGhost(p.getOffhandItem())) {
					p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
				}
				if (p.containerMenu != null && isGhost(p.containerMenu.getCarried())) {
					p.containerMenu.setCarried(ItemStack.EMPTY);
				}

				// 4) Ubierz aktywny kostium w puste sloty (zwykła zbroja na wierzchu zostaje).
				if (active != null) {
					for (EquipmentSlot slot : SLOTS) {
						if (p.getItemBySlot(slot).isEmpty()) {
							p.setItemSlot(slot, ghost(active.pieceFor(slot), active));
						}
					}
				}
			}
		});

		CommandRegistrationCallback.EVENT.register((d, reg, env) -> d.register(Commands.literal("zdejmijkostium").executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayer();
			if (p == null) {
				ctx.getSource().sendFailure(Component.literal("Tej komendy może użyć tylko gracz."));
				return 0;
			}
			Costume c = ACTIVE.remove(p.getUUID());
			if (c == null) {
				ctx.getSource().sendFailure(Component.literal("Nie masz założonego kostiumu."));
				return 0;
			}
			save();
			for (EquipmentSlot slot : SLOTS) {
				if (isGhost(p.getItemBySlot(slot))) {
					p.setItemSlot(slot, ItemStack.EMPTY);
				}
			}
			ItemStack stack = new ItemStack(c.chest());
			if (p.getMainHandItem().isEmpty()) {
				p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			} else {
				give(p, stack);
			}
			p.sendSystemMessage(Component.literal("Zdjęto kostium: " + c.name() + ".").withStyle(ChatFormatting.YELLOW));
			return 1;
		})));
	}
}
