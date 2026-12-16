package com.example.mymod;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Blok widmo: po postawieniu od razu znika i na pewien czas obniża maksymalny limit serc pobliskim graczom (promień 5 bloków). Cooldown 2 min. */
public class BlokWidmoBlock extends Block {
	public static final int COOLDOWN_TICKS = 2 * 60 * 20;
	public static final double RADIUS = 5.0;
	/** O ile punktów HP (10 serc) obniżamy maksimum oraz na jak długo (wartości nie podane w specyfikacji, do potwierdzenia). */
	public static final double HEALTH_REDUCTION = 10.0;
	public static final int REDUCTION_TICKS = 30 * 20;
	private static final java.util.Map<LivingEntity, Long> RESTORE_AT = new java.util.HashMap<>();
	private static final net.minecraft.resources.Identifier MOD_ID = net.minecraft.resources.Identifier.fromNamespaceAndPath("mymod", "blok_widmo_hp");

	public BlokWidmoBlock(Properties properties) {
		super(properties);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}
		serverLevel.removeBlock(pos, false);
		if (placer instanceof Player player) {
			player.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
		}
		AABB area = new AABB(pos).inflate(RADIUS);
		List<Player> victims = serverLevel.getEntitiesOfClass(Player.class, area,
				e -> e.isAlive() && !e.isSpectator() && e != placer);
		for (Player victim : victims) {
			var attr = victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
			if (attr == null) {
				continue;
			}
			attr.removeModifier(MOD_ID);
			double cut = Math.min(HEALTH_REDUCTION, Math.max(0.0, attr.getValue() - 2.0)); // zawsze zostaje min. 1 serce
			attr.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(MOD_ID, -cut,
					net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
			if (victim.getHealth() > victim.getMaxHealth()) {
				victim.setHealth(victim.getMaxHealth());
			}
			RESTORE_AT.put(victim, serverLevel.getGameTime() + REDUCTION_TICKS);
		}
	}

	/** Co tick: przywraca maksimum serc po upływie czasu (wołane z MyMod). */
	public static void tickRestore(net.minecraft.server.MinecraftServer server) {
		java.util.Iterator<java.util.Map.Entry<LivingEntity, Long>> it = RESTORE_AT.entrySet().iterator();
		long now = server.overworld().getGameTime();
		while (it.hasNext()) {
			java.util.Map.Entry<LivingEntity, Long> e = it.next();
			LivingEntity v = e.getKey();
			if (v.isRemoved() || now >= e.getValue()) {
				var attr = v.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
				if (attr != null) {
					attr.removeModifier(MOD_ID);
				}
				it.remove();
			}
		}
	}
}
