package com.example.mymod;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Pety: prawy klik na itemie przywołuje peta (item znika z ekwipunku). Pet (unoszący się item) chodzi za graczem i daje bonus.
 * Jeden pet naraz. /zdejmijpeta chowa peta i od razu daje jego item do ręki. Stan peta jest zapisywany (przeżywa wylogowanie i restart).
 * Nowy pet = jedna linia w PETS + item w ModItems.
 */
public final class PetManager {
	/** hp = dodatkowe punkty zdrowia (2 = 1 serce), dmg = dodatkowe punkty obrażeń (2 = 1 serce). */
	private record Pet(String id, String name, Supplier<Item> item, double hp, double dmg, String effect, int amp, double reduce, boolean noHunger, double dripReduce, boolean doubleOre) {
	}

	private static final Map<String, Pet> PETS = new LinkedHashMap<>();

	static {
		reg(new Pet("pet_aniolek", "Aniołek", () -> ModItems.PET_ANIOLEK, 4.0, 0.0, null, 0, 0.0, false, 0.0, false)); // +2 serca
		reg(new Pet("pet_pudzianek", "Pudzianek", () -> ModItems.PET_PUDZIANEK, 0.0, 2.0, null, 0, 0.0, false, 0.0, false)); // +2 obrażeń
		reg(new Pet("pet_pedziwiatr", "Pędziwiatr", () -> ModItems.PET_PEDZIWIATR, 0.0, 0.0, "speed", 1, 0.0, false, 0.0, false)); // stała Szybkość II
		reg(new Pet("pet_pancernik", "Pancernik", () -> ModItems.PET_PANCERNIK, 0.0, 0.0, null, 0, 0.10, false, 0.0, false)); // -10% wszystkich obrażeń
		reg(new Pet("pet_glodomorek", "Głodomorek", () -> ModItems.PET_GLODOMOREK, 0.0, 0.0, null, 0, 0.0, true, 0.0, false)); // nigdy nie głodny
		reg(new Pet("pet_skalniaczek", "Skalniaczek", () -> ModItems.PET_SKALNIACZEK, 0.0, 0.0, null, 0, 0.0, false, 0.5, false)); // -50% obrażeń od dripstone
		reg(new Pet("pet_biznesmenik", "Biznesmenik", () -> ModItems.PET_BIZNESMENIK, 0.0, 0.0, "speed", 1, 0.0, false, 0.0, true)); // x2 drop z surowców + Szybkość II
	}

	private static void reg(Pet p) {
		PETS.put(p.id(), p);
	}

	private static final String TAG = "anarchia_pet";
	private static final Identifier HP_ID = Identifier.fromNamespaceAndPath(MyMod.MOD_ID, "pet_hp");
	private static final Identifier DMG_ID = Identifier.fromNamespaceAndPath(MyMod.MOD_ID, "pet_dmg");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static final Map<UUID, String> ACTIVE = new HashMap<>();
	private static final Map<UUID, ItemEntity> ENT = new HashMap<>();
	private static boolean spawning = false;

	private PetManager() {
	}

	private static boolean isOre(net.minecraft.world.level.block.state.BlockState s) {
		return s.is(net.minecraft.tags.BlockTags.COAL_ORES) || s.is(net.minecraft.tags.BlockTags.IRON_ORES)
				|| s.is(net.minecraft.tags.BlockTags.COPPER_ORES) || s.is(net.minecraft.tags.BlockTags.GOLD_ORES)
				|| s.is(net.minecraft.tags.BlockTags.LAPIS_ORES) || s.is(net.minecraft.tags.BlockTags.REDSTONE_ORES)
				|| s.is(net.minecraft.tags.BlockTags.DIAMOND_ORES) || s.is(net.minecraft.tags.BlockTags.EMERALD_ORES)
				|| s.is(net.minecraft.world.level.block.Blocks.NETHER_QUARTZ_ORE)
				|| s.is(net.minecraft.world.level.block.Blocks.ANCIENT_DEBRIS);
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("anarchia_ffa_pets.json");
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
						if (PETS.containsKey(e.getValue())) {
							ACTIVE.put(UUID.fromString(e.getKey()), e.getValue());
						}
					}
				}
			}
		} catch (IOException | RuntimeException e) {
			MyMod.LOGGER.warn("Nie udało się wczytać petów: {}", e.toString());
		}
	}

	private static void save() {
		try {
			Map<String, String> out = new HashMap<>();
			for (Map.Entry<UUID, String> e : ACTIVE.entrySet()) {
				out.put(e.getKey().toString(), e.getValue());
			}
			Files.writeString(file(), GSON.toJson(out), StandardCharsets.UTF_8);
		} catch (IOException | RuntimeException e) {
			MyMod.LOGGER.warn("Nie udało się zapisać petów: {}", e.toString());
		}
	}

	/** Przywołuje peta. Jeśli gracz ma już jakiegoś, tamten wraca do jego ekwipunku, a nowy go zastępuje. */
	public static boolean summon(ServerPlayer p, String petId) {
		Pet pet = PETS.get(petId);
		if (pet == null) {
			return false;
		}
		Pet old = PETS.get(ACTIVE.get(p.getUUID()));
		if (old != null) {
			despawn(p.getUUID());
			ItemStack back = new ItemStack(old.item().get());
			if (!p.getInventory().add(back)) {
				p.drop(back, false);
			}
			p.sendSystemMessage(Component.literal("Zamieniono peta: " + old.name() + " -> " + pet.name() + ". Stary pet wrócił do ekwipunku.")
					.withStyle(ChatFormatting.GREEN));
		} else {
			p.sendSystemMessage(Component.literal("Przywołano peta: " + pet.name() + ". Zdejmiesz go komendą /zdejmijpeta.")
					.withStyle(ChatFormatting.GREEN));
		}
		ACTIVE.put(p.getUUID(), petId);
		save();
		return true;
	}

	private static void despawn(UUID id) {
		ItemEntity e = ENT.remove(id);
		if (e != null && !e.isRemoved()) {
			e.discard();
		}
	}

	private static void applyBonus(ServerPlayer p, Pet pet) {
		boolean hasHp = false;
		AttributeInstance hp = p.getAttribute(Attributes.MAX_HEALTH);
		if (hp != null) {
			hasHp = hp.getModifier(HP_ID) != null;
			boolean want = pet != null && pet.hp() > 0;
			if (want && !hasHp) {
				hp.addTransientModifier(new AttributeModifier(HP_ID, pet.hp(), AttributeModifier.Operation.ADD_VALUE));
			} else if (!want && hasHp) {
				hp.removeModifier(HP_ID);
				if (p.getHealth() > p.getMaxHealth()) {
					p.setHealth(p.getMaxHealth());
				}
			}
		}
		AttributeInstance dmg = p.getAttribute(Attributes.ATTACK_DAMAGE);
		if (dmg != null) {
			boolean has = dmg.getModifier(DMG_ID) != null;
			boolean want = pet != null && pet.dmg() > 0;
			if (want && !has) {
				dmg.addTransientModifier(new AttributeModifier(DMG_ID, pet.dmg(), AttributeModifier.Operation.ADD_VALUE));
			} else if (!want && has) {
				dmg.removeModifier(DMG_ID);
			}
		}
	}

	private static ItemEntity spawn(ServerLevel level, ServerPlayer p, Pet pet) {
		ItemEntity ie = new ItemEntity(level, p.getX(), p.getY() + 1.0, p.getZ(), new ItemStack(pet.item().get()));
		ie.setNeverPickUp();
		ie.setUnlimitedLifetime();
		ie.setNoGravity(true);
		ie.setInvulnerable(true);
		ie.setCustomName(Component.literal(TAG));
		spawning = true;
		try {
			level.addFreshEntity(ie);
		} finally {
			spawning = false;
		}
		return ie;
	}

	private static boolean isPetEntity(ItemEntity ie) {
		Component n = ie.getCustomName();
		return n != null && TAG.equals(n.getString());
	}

	private static java.lang.reflect.Field syncField;
	private static boolean syncFieldSearched = false;

	/** Ustawia flagę "wyślij pozycję teraz" - nazwa pola zależy od wersji gry, więc szukamy jej refleksją. */
	private static void forceSync(ItemEntity e) {
		if (!syncFieldSearched) {
			syncFieldSearched = true;
			for (String name : new String[] { "hasImpulse", "needsSync", "hurtMarked" }) {
				try {
					java.lang.reflect.Field f = net.minecraft.world.entity.Entity.class.getField(name);
					if (f.getType() == boolean.class) {
						syncField = f;
						break;
					}
				} catch (ReflectiveOperationException | RuntimeException ignored) {
					// próbujemy następną nazwę
				}
			}
		}
		if (syncField != null) {
			try {
				syncField.setBoolean(e, true);
			} catch (ReflectiveOperationException | RuntimeException ignored) {
				syncField = null;
			}
		}
	}

	private static void follow(ServerPlayer p, ItemEntity e, long tick) {
		double yaw = Math.toRadians(p.getYRot());
		// prawe ramię: 0.45 w prawo i 0.1 do tyłu, nad ramieniem (y + 1.55; przy skradaniu niżej)
		double side = 0.45, back = 0.1;
		double tx = p.getX() + Math.sin(yaw) * back - Math.cos(yaw) * side;
		double tz = p.getZ() - Math.cos(yaw) * back - Math.sin(yaw) * side;
		double ty = p.getY() + (p.isCrouching() ? 1.3 : 1.55) + 0.03 * Math.sin(tick * 0.15);
		double dx = tx - e.getX(), dy = ty - e.getY(), dz = tz - e.getZ();
		if (dx * dx + dy * dy + dz * dz > 36.0) {
			e.setPos(tx, ty, tz);
		} else {
			e.setPos(e.getX() + dx * 0.6, e.getY() + dy * 0.6, e.getZ() + dz * 0.6);
		}
		e.setDeltaMovement(Vec3.ZERO);
		forceSync(e); // wymusza wysyłanie pozycji co tick (inaczej item aktualizuje się co sekundę)
	}

	public static void initialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> load());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			save();
			for (UUID id : new java.util.ArrayList<>(ENT.keySet())) {
				despawn(id);
			}
		});
		// Pet zapisany razem ze światem po restarcie wróciłby jako duplikat - kasujemy takie osierocone.
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (!spawning && entity instanceof ItemEntity ie && isPetEntity(ie)) {
				ie.discard();
			}
		});
		// Pancernik: -10% wszystkich obrażeń (oddajemy 10% otrzymanych obrażeń).
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			if (blocked || damageTaken <= 0.0F || !(entity instanceof ServerPlayer sp) || !sp.isAlive()) {
				return;
			}
			Pet pet = PETS.get(ACTIVE.get(sp.getUUID()));
			if (pet != null && pet.reduce() > 0) {
				sp.heal((float) (damageTaken * pet.reduce()));
			}
			// Skalniaczek: -50% obrażeń od dripstone (stalagmit i spadający stalaktyt).
			if (pet != null && pet.dripReduce() > 0 && (source.is(DamageTypes.STALAGMITE) || source.is(DamageTypes.FALLING_STALACTITE))) {
				sp.heal((float) (damageTaken * pet.dripReduce()));
			}
		});
		// Biznesmenik: podwaja drop z rud (surowców). Pomija silk touch (żeby nie dublować samych bloków rudy).
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl) || !isOre(state)) {
				return;
			}
			Pet pet = PETS.get(ACTIVE.get(sp.getUUID()));
			if (pet == null || !pet.doubleOre()) {
				return;
			}
			for (ItemStack drop : net.minecraft.world.level.block.Block.getDrops(state, sl, pos, blockEntity, sp, sp.getMainHandItem())) {
				if (drop.getItem() == state.getBlock().asItem()) {
					return; // silk touch - nie dublujemy
				}
				net.minecraft.world.level.block.Block.popResource(sl, pos, drop.copy());
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> despawn(handler.getPlayer().getUUID()));

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				Pet pet = PETS.get(ACTIVE.get(p.getUUID()));
				applyBonus(p, pet);
				if (pet == null || !p.isAlive() || p.isSpectator() || !(p.level() instanceof ServerLevel level)) {
					despawn(p.getUUID());
					continue;
				}
				if (pet.effect() != null && server.getTickCount() % 10 == 0) {
					p.addEffect(new MobEffectInstance(EffectUtil.get(pet.effect()), 40, pet.amp(), true, false, true));
				}
				if (pet.noHunger()) {
					p.getFoodData().setFoodLevel(20);
					p.getFoodData().setSaturation(5.0F);
				}
				ItemEntity e = ENT.get(p.getUUID());
				if (e == null || e.isRemoved() || e.level() != level) {
					despawn(p.getUUID());
					e = spawn(level, p, pet);
					ENT.put(p.getUUID(), e);
				}
				follow(p, e, server.getTickCount());
			}
		});

		CommandRegistrationCallback.EVENT.register((d, reg, env) -> d.register(Commands.literal("zdejmijpeta").executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayer();
			if (p == null) {
				ctx.getSource().sendFailure(Component.literal("Tej komendy może użyć tylko gracz."));
				return 0;
			}
			Pet pet = PETS.get(ACTIVE.get(p.getUUID()));
			if (pet == null) {
				ctx.getSource().sendFailure(Component.literal("Nie masz przywołanego peta."));
				return 0;
			}
			ACTIVE.remove(p.getUUID());
			save();
			despawn(p.getUUID());
			applyBonus(p, null);
			ItemStack stack = new ItemStack(pet.item().get());
			if (p.getMainHandItem().isEmpty()) {
				p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			} else if (!p.getInventory().add(stack)) {
				p.drop(stack, false);
			}
			p.sendSystemMessage(Component.literal("Zdjęto peta: " + pet.name() + ".").withStyle(ChatFormatting.YELLOW));
			return 1;
		})));
	}
}
