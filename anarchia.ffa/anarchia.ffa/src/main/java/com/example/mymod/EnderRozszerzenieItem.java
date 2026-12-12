package com.example.mymod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Rozszerzenie Ender Chesta: prawy klik dodaje 9 miejsc (maksymalnie 3 razy). */
public class EnderRozszerzenieItem extends Item {
	public EnderRozszerzenieItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		ItemStack stack = player.getItemInHand(hand);
		if (EnderChestManager.addUpgrade(sp)) {
			stack.shrink(1);
			int total = 27 + EnderChestManager.upgrades(sp) * 9;
			sp.sendSystemMessage(Component.literal("Ender Chest ma teraz " + total + " miejsc!"), true);
			return InteractionResult.SUCCESS;
		}
		sp.sendSystemMessage(Component.literal("Ender Chest ma już maksymalną liczbę rozszerzeń (54 miejsca)."), true);
		return InteractionResult.FAIL;
	}
}
