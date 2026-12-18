package com.example.mymod;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Każda eventówka jest niezniszczalna, niezależnie od tego, co się z nią robi: co 2 tyki naprawiamy
 * wszystkie przedmioty z opisem eventowym w ekwipunku (także zbroję i drugą rękę).
 */
public final class EventNiezniszczalneHandler {
	private EventNiezniszczalneHandler() {
	}

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 2 != 0) {
				return;
			}
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				Inventory inv = player.getInventory();
				for (int i = 0; i < inv.getContainerSize(); i++) {
					ItemStack stack = inv.getItem(i);
					if (stack.isEmpty() || !stack.isDamaged()) {
						continue;
					}
					String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
					if (Opisy.nameColor(id) != null) {
						stack.setDamageValue(0);
					}
				}
			}
		});
	}
}
