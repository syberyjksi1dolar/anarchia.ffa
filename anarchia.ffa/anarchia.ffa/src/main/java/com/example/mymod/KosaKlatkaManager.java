package com.example.mymod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;

/**
 * Klatka z Kosy: 6 x 6 x 7 (wysokość) ze szkła razem z podłogą, na 15 sekund.
 *  - w środku wszyscy mogą stawiać bloki i niszczyć tylko te, które sami postawili,
 *  - ściany, sufit i podłoga są niezniszczalne i odporne na wybuchy (od razu się odbudowują),
 *  - po 15 s postawione bloki znikają, a ściany i podłoga wracają do poprzednich (zwykłych, zniszczalnych) bloków,
 *  - właściciel dostaje Pośpiech V i Siłę I, zamknięty byt dostaje Ślepotę i Nudności.
 */
public final class KosaKlatkaManager {
	public static final int DURATION_TICKS = 12 * 20;
	private static final int WIDTH = 15; // granica świata 15x15
	private static final int HEIGHT = 7; // podłoga i sufit z bloków bariery
	private static final double REACH = 6.0;
	private static final double MAX_DISTANCE = 3.5;

	private static final class Cage {
		final ServerLevel level;
		final long expiresAt;
		final int minX, maxX, minY, maxY, minZ, maxZ;
		final Map<BlockPos, BlockState> wallOriginals = new HashMap<>();
		final Map<BlockPos, BlockState> interior = new HashMap<>();
		final ServerPlayer owner;
		final LivingEntity target;
		final List<Entity> hidden = new ArrayList<>();

		Cage(ServerLevel level, long expiresAt, int minX, int minY, int minZ, ServerPlayer owner, LivingEntity target) {
			this.level = level;
			this.owner = owner;
			this.target = target;
			this.expiresAt = expiresAt;
			this.minX = minX;
			this.maxX = minX + WIDTH - 1;
			this.minY = minY;
			this.maxY = minY + HEIGHT; // minY to teraz podłoga, więc wysokość środka i sufit bez zmian
			this.minZ = minZ;
			this.maxZ = minZ + WIDTH - 1;
		}

		boolean contains(BlockPos p) {
			return p.getX() >= minX && p.getX() <= maxX && p.getY() >= minY && p.getY() <= maxY
					&& p.getZ() >= minZ && p.getZ() <= maxZ;
		}

		boolean isWall(BlockPos p) {
			return p.getY() == maxY || p.getY() == minY; // tylko podłoga i sufit; ścian z bloków nie ma, jest granica świata
		}
	}

	private static final List<Cage> CAGES = new ArrayList<>();

	private KosaKlatkaManager() {
	}

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> tick());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (Cage c : CAGES) {
				restore(c);
			}
			CAGES.clear();
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> canBreak(level, pos));
	}

	private static Cage find(Level level, BlockPos pos) {
		for (Cage c : CAGES) {
			if (c.level == level && c.contains(pos)) {
				return c;
			}
		}
		return null;
	}

	/** Niszczyć wolno tylko bloki postawione w środku klatki. Ściany, sufit i teren nie. */
	private static boolean canBreak(Level level, BlockPos pos) {
		Cage cage = find(level, pos);
		if (cage == null) {
			return true;
		}
		if (cage.isWall(pos)) {
			return false;
		}
		BlockState original = cage.interior.get(pos);
		return original != null && level.getBlockState(pos) != original;
	}

	public static boolean tryCage(ServerLevel level, ServerPlayer player) {
		Vec3 look = player.getLookAngle();
		LivingEntity target = null;
		double best = Double.MAX_VALUE;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(REACH),
				x -> x != player && x.isAlive() && !x.isSpectator() && !GrinchCostumeHandler.isImmune(x))) {
			Vec3 to = e.position().add(0.0, e.getBbHeight() / 2.0, 0.0).subtract(player.getEyePosition());
			double dist = to.length();
			if (dist > MAX_DISTANCE + 0.5 || to.normalize().dot(look) < 0.8) {
				continue;
			}
			if (dist < best) {
				best = dist;
				target = e;
			}
		}
		if (target == null) {
			return false;
		}

		Vec3 mid = player.position().add(target.position()).scale(0.5);
		int minX = (int) Math.floor(mid.x) - WIDTH / 2;
		int minZ = (int) Math.floor(mid.z) - WIDTH / 2;
		int minY = (int) Math.floor(Math.min(player.getY(), target.getY()));
		Cage cage = new Cage(level, level.getGameTime() + DURATION_TICKS, minX, minY - 1, minZ, player, target); // minY - 1 = podłoga z bariery
		if (!cage.contains(player.blockPosition()) || !cage.contains(target.blockPosition())
				|| cage.isWall(player.blockPosition()) || cage.isWall(target.blockPosition())) {
			return false; // nie mieszczą się oboje w środku
		}

		BlockState glass = Blocks.BARRIER.defaultBlockState();
		for (int x = cage.minX; x <= cage.maxX; x++) {
			for (int z = cage.minZ; z <= cage.maxZ; z++) {
				for (int y = cage.minY; y <= cage.maxY; y++) {
					BlockPos pos = new BlockPos(x, y, z);
					if (!level.isInWorldBounds(pos)) {
						continue;
					}
					if (cage.isWall(pos)) {
						BlockState old = level.getBlockState(pos);
						if (old.is(Blocks.BARRIER) || level.getBlockEntity(pos) != null || old.getDestroySpeed(level, pos) < 0) {
							continue;
						}
						cage.wallOriginals.put(pos, old);
						level.setBlock(pos, glass, Block.UPDATE_CLIENTS);
					} else {
						cage.interior.put(pos, level.getBlockState(pos));
					}
				}
			}
		}
		CAGES.add(cage);

		EffectUtil.give(player, "speed", DURATION_TICKS, 1);        // Szybkość (poziom nie podany w opisie: II)
		EffectUtil.give(player, "haste", DURATION_TICKS, 4);        // Pośpiech V
		EffectUtil.give(player, "regeneration", DURATION_TICKS, 1); // Regeneracja (poziom nie podany w opisie: II)
		startBorder(cage);
		hideOthers(cage);
		EffectUtil.give(target, "blindness", DURATION_TICKS, 0);
		EffectUtil.give(target, "nausea", DURATION_TICKS, 0);
		return true;
	}

	private static void tick() {
		Iterator<Cage> it = CAGES.iterator();
		while (it.hasNext()) {
			Cage cage = it.next();
			// Koniec: upłynął czas albo zabito byt, którego zamknięto (granica znika, byty wracają).
			if (cage.level.getGameTime() >= cage.expiresAt || !cage.target.isAlive() || cage.target.isRemoved()
					|| !cage.owner.isAlive() || cage.owner.isRemoved()) {
				restore(cage);
				it.remove();
				continue;
			}
			// Wybuchy nie rozwalają podłogi i sufitu: zniszczona bariera od razu wraca.
			for (BlockPos wall : cage.wallOriginals.keySet()) {
				if (!cage.level.getBlockState(wall).is(Blocks.BARRIER)) {
					cage.level.setBlock(wall, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
			if (cage.level.getGameTime() % 10 == 0) {
				hideOthers(cage); // nowe byty też znikają
			}
		}
	}

	private static WorldBorder cageBorder(Cage cage) {
		WorldBorder b = new WorldBorder();
		b.setCenter(cage.minX + WIDTH / 2.0, cage.minZ + WIDTH / 2.0);
		b.setSize(WIDTH);
		return b;
	}

	/** Pokazuje obu graczom (tylko im) granicę świata 15x15 zamiast ścian. */
	private static void startBorder(Cage cage) {
		WorldBorder b = cageBorder(cage);
		cage.owner.connection.send(new ClientboundInitializeBorderPacket(b));
		if (cage.target instanceof ServerPlayer tp) {
			tp.connection.send(new ClientboundInitializeBorderPacket(b));
		}
	}

	/** Wszystkie inne byty znikają (dla dwóch graczy w klatce): zostajecie tylko wy. */
	private static void hideOthers(Cage cage) {
		var box = new net.minecraft.world.phys.AABB(cage.minX - 48, cage.minY - 48, cage.minZ - 48,
				cage.maxX + 48, cage.maxY + 48, cage.maxZ + 48);
		List<Entity> all = cage.level.getEntitiesOfClass(Entity.class, box, e -> e != cage.owner && e != cage.target);
		if (all.isEmpty()) {
			return;
		}
		int[] ids = new int[all.size()];
		for (int i = 0; i < ids.length; i++) {
			ids[i] = all.get(i).getId();
			if (!cage.hidden.contains(all.get(i))) {
				cage.hidden.add(all.get(i));
			}
		}
		cage.owner.connection.send(new ClientboundRemoveEntitiesPacket(ids));
		if (cage.target instanceof ServerPlayer tp) {
			tp.connection.send(new ClientboundRemoveEntitiesPacket(ids));
		}
	}

	private static void restore(Cage cage) {
		// Granica znika, a ukryte byty wracają (ponowne śledzenie wysyła je graczom jeszcze raz).
		if (!cage.owner.isRemoved()) {
			cage.owner.connection.send(new ClientboundInitializeBorderPacket(cage.level.getWorldBorder()));
		}
		if (cage.target instanceof ServerPlayer tp && !tp.isRemoved()) {
			tp.connection.send(new ClientboundInitializeBorderPacket(cage.level.getWorldBorder()));
		}
		for (Entity e : cage.hidden) {
			if (!e.isRemoved()) {
				cage.level.getChunkSource().removeEntity(e);
				cage.level.getChunkSource().addEntity(e);
			}
		}
		cage.hidden.clear();
		// Postawione bloki znikają (wracają do tego, co było w środku na początku).
		for (Map.Entry<BlockPos, BlockState> e : cage.interior.entrySet()) {
			if (cage.level.getBlockState(e.getKey()) != e.getValue()) {
				cage.level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS);
			}
		}
		for (Map.Entry<BlockPos, BlockState> e : cage.wallOriginals.entrySet()) {
			cage.level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS);
		}
	}

	@SuppressWarnings("unused")
	private static UUID unused() {
		return null;
	}
}
