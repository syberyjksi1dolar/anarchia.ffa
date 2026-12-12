package com.example.mymod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Wata Cukrowa: naprawia do pełna całą noszoną zbroję i narzędzia w rękach. Bez cooldownu, zużywalna. */
public class WataCukrowaItem extends Item {
	public WataCukrowaItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		int fixed = 0;
		for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
				EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND }) {
			ItemStack gear = player.getItemBySlot(slot);
			if (!gear.isEmpty() && gear.isDamaged()) { // naprawia do pełnej wytrzymałości, np. zbroja z 2 użyciami wraca do maksimum
				gear.setDamageValue(0);
				fixed++;
			}
		}
		if (fixed == 0) {
			sp.sendSystemMessage(Component.literal("Twój sprzęt nie wymaga naprawy"), true);
			return InteractionResult.FAIL;
		}
		sp.sendSystemMessage(Component.literal("Wata Cukrowa naprawiła cały twój sprzęt do pełna! (" + fixed + ")"), true);
		if (!player.getAbilities().instabuild) {
			player.getItemInHand(hand).shrink(1);
		}
		return InteractionResult.SUCCESS;
	}
}
