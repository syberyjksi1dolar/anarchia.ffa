package com.example.mymod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Cudowna Latarnia (fontanna): aktywna 30 s. Efekty (Regeneracja V 20 s, Absorpcja VI 10 s, Siła II 10 s) działają
 * w zasięgu 30 kratek: po wyjściu poza zasięg oraz po zniszczeniu fontanny (albo jej wygaśnięciu) są zdejmowane.
 */
public final class LatarniaManager {
	public static final double RANGE = 30.0;

	private static final class Lamp {
		final ServerLevel level;
		final BlockPos pos;
		final long expiresAt;
		final UUID owner;
		boolean effectsOn = true;

		Lamp(ServerLevel level, BlockPos pos, long expiresAt, UUID owner) {
			this.level = level;
			this.pos = pos;
			this.expiresAt = expiresAt;
			this.owner = owner;
		}
	}

	private static final List<Lamp> LAMPS = new ArrayList<>();

	private LatarniaManager() {
	}

	public static void register(ServerLevel level, BlockPos pos, UUID owner) {
		LAMPS.add(new Lamp(level, pos.immutable(), level.getGameTime() + CudownaLatarniaBlock.LIFETIME_TICKS, owner));
	}

	private static void clearEffects(Lamp lamp) {
		if (!lamp.effectsOn || lamp.level.getServer() == null) {
			return;
		}
		lamp.effectsOn = false;
		ServerPlayer p = lamp.level.getServer().getPlayerList().getPlayer(lamp.owner);
		if (p != null) {
			p.removeEffect(EffectUtil.get("regeneration"));
			p.removeEffect(EffectUtil.get("absorption"));
			p.removeEffect(EffectUtil.get("strength"));
		}
	}

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Iterator<Lamp> it = LAMPS.iterator();
			while (it.hasNext()) {
				Lamp lamp = it.next();
				boolean present = lamp.level.hasChunkAt(lamp.pos) && lamp.level.getBlockState(lamp.pos).is(ModBlocks.CUDOWNA_LATARNIA);
				if (!present) {
					// fontanna zniszczona: efekty znikają
					clearEffects(lamp);
					it.remove();
					continue;
				}
				if (lamp.level.getGameTime() >= lamp.expiresAt) {
					lamp.level.removeBlock(lamp.pos, false);
					clearEffects(lamp);
					it.remove();
					continue;
				}
				if (lamp.effectsOn && lamp.level.getGameTime() % 10 == 0) {
					ServerPlayer p = server.getPlayerList().getPlayer(lamp.owner);
					if (p == null || p.level() != lamp.level || p.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(lamp.pos)) > RANGE) {
						clearEffects(lamp); // poza zasięgiem 30 kratek efekty nie działają
					}
				}
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (Lamp lamp : LAMPS) {
				if (lamp.level.getBlockState(lamp.pos).is(ModBlocks.CUDOWNA_LATARNIA)) {
					lamp.level.removeBlock(lamp.pos, false);
				}
			}
			LAMPS.clear();
		});
	}
}
