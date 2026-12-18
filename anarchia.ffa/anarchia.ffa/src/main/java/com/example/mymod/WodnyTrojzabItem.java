package com.example.mymod;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * Hydro Trójząb:
 *  - prawy klik: wystrzeliwuje trójząb, który po trafieniu w byt lub blok wywołuje piorun, zadaje obrażenia
 *    i odpycha pobliskich przeciwników (cooldown 2 minuty),
 *  - SHIFT + prawy klik: wystrzeliwuje ciebie w dowolnym miejscu (torpeda bez wody z animacją jak przy trójzębie, cooldown 30 sekund).
 * Niezniszczalny (jak każda eventówka); trwałość 884 jest tylko wartością przedmiotu.
 */
public class WodnyTrojzabItem extends Item {
	public WodnyTrojzabItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS;
		}

		boolean used;
		if (player.isShiftKeyDown()) {
			used = WodnyTrojzabManager.tryTorpedo(serverLevel, serverPlayer);
		} else {
			used = WodnyTrojzabManager.tryThrow(serverLevel, serverPlayer);
		}
		return InteractionResult.SUCCESS;
	}
}
