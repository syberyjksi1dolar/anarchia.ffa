package com.example.mymod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Bombarda maxima: prawy klik wystrzeliwuje kulę ognia (animacja jak Fire Ball). Po uderzeniu wybucha jak TNT
 * i niszczy bloki w zasięgu wybuchu (skała macierzysta zostaje). Zużywalna, stackuje się do 64.
 */
public class BombaMaksimaItem extends Item {
	public static final float POWER = 4.0F; // moc wybuchu TNT
	private static final double SPEED = 1.2;
	private static final int MAX_TICKS = 100;

	private static final class Shot {
		final ServerLevel level;
		final Entity fireball;
		final Entity owner;
		final Vec3 dir;
		Vec3 last;
		int ticks;

		Shot(ServerLevel level, Entity fireball, Entity owner, Vec3 dir) {
			this.level = level;
			this.fireball = fireball;
			this.owner = owner;
			this.dir = dir;
			this.last = fireball.position();
		}
	}

	private static final List<Shot> SHOTS = new ArrayList<>();

	public BombaMaksimaItem(Properties properties) {
		super(properties);
	}

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Iterator<Shot> it = SHOTS.iterator();
			while (it.hasNext()) {
				Shot s = it.next();
				s.ticks++;
				boolean hit = s.fireball.isRemoved();
				if (!hit && s.ticks < MAX_TICKS) {
					s.last = s.fireball.position();
					s.fireball.setDeltaMovement(s.dir.scale(SPEED)); // leci prosto
					continue;
				}
				if (!hit) {
					s.last = s.fireball.position();
					s.fireball.discard();
				}
				s.level.explode(s.owner, s.last.x, s.last.y, s.last.z, POWER, Level.ExplosionInteraction.TNT);
				it.remove();
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (Shot s : SHOTS) {
				s.fireball.discard();
			}
			SHOTS.clear();
		});
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return InteractionResult.SUCCESS;
		}
		Entity fb = EntityType.FIREBALL.create(serverLevel, EntitySpawnReason.TRIGGERED);
		if (fb == null) {
			return InteractionResult.FAIL;
		}
		Vec3 dir = player.getLookAngle();
		fb.setPos(player.getX() + dir.x, player.getEyeY() - 0.2 + dir.y, player.getZ() + dir.z);
		fb.setDeltaMovement(dir.scale(SPEED));
		serverLevel.addFreshEntity(fb);
		SHOTS.add(new Shot(serverLevel, fb, player, dir));
		serverLevel.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.0F, 1.0F);
		if (!player.getAbilities().instabuild) {
			ItemStack stack = player.getItemInHand(hand);
			stack.shrink(1);
		}
		return InteractionResult.SUCCESS;
	}
}
