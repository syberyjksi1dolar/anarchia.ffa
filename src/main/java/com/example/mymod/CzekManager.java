package com.example.mymod;

import java.util.List;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.LongArgumentType;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * Czeki: /wyplacczek [kwota] zamienia pieniądze z konta na papier "Czek N$" (prawy klik wpłaca je z powrotem),
 * /czek [kwota] to komenda administratora - czek na dowolną kwotę bez opłaty.
 * Kwota jest w pełnych dolarach (konto trzyma grosze, 1$ = 100).
 */
public final class CzekManager {
	private static final String PREFIX = "Wartość: ";

	private CzekManager() {
	}

	private static ItemStack makeCheck(long dollars) {
		ItemStack s = new ItemStack(Items.PAPER);
		s.set(DataComponents.CUSTOM_NAME, Component.literal("Czek " + dollars + "$").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		s.set(DataComponents.LORE, new ItemLore(List.of(
				Component.literal(PREFIX + dollars + "$").withStyle(ChatFormatting.YELLOW),
				Component.literal("Prawy klik: wpłać na konto").withStyle(ChatFormatting.GRAY))));
		return s;
	}

	/** Kwota w dolarach z czeku albo -1, gdy to nie czek. */
	private static long valueOf(ItemStack s) {
		if (!s.is(Items.PAPER)) return -1;
		ItemLore lore = s.get(DataComponents.LORE);
		if (lore == null || lore.lines().isEmpty()) return -1;
		String l = lore.lines().get(0).getString();
		if (!l.startsWith(PREFIX) || !l.endsWith("$")) return -1;
		try {
			return Long.parseLong(l.substring(PREFIX.length(), l.length() - 1));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	private static void title(ServerPlayer p, String text, ChatFormatting color) {
		p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 50, 10));
		p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(text).withStyle(color, ChatFormatting.BOLD)));
	}

	private static void give(ServerPlayer p, ItemStack check) {
		if (p.getMainHandItem().isEmpty()) {
			p.setItemInHand(InteractionHand.MAIN_HAND, check); // czek od razu w ręce
		} else if (!p.getInventory().add(check)) {
			p.drop(check, false);
		}
	}

	public static void initialize() {
		CommandRegistrationCallback.EVENT.register((d, reg, env) -> {
			d.register(Commands.literal("wyplacczek").then(Commands.argument("kwota", LongArgumentType.longArg(1, 1_000_000_000L))
					.executes(ctx -> {
						ServerPlayer p = ctx.getSource().getPlayerOrException();
						long dollars = LongArgumentType.getLong(ctx, "kwota");
						long cents = dollars * 100L;
						if (Pieniadze.get(p) < cents) {
							title(p, "Nie możesz wypłacić czeku!", ChatFormatting.RED);
							return 0;
						}
						if (!Pieniadze.add(p, -cents)) {
							title(p, "Nie możesz wypłacić czeku!", ChatFormatting.RED);
							return 0;
						}
						give(p, makeCheck(dollars));
						p.sendSystemMessage(Component.literal("💵 Wypłacono czek na " + dollars + "$. Zostało ci " + Pieniadze.format(p) + "."), false);
						return Command.SINGLE_SUCCESS;
					})));
			d.register(Commands.literal("czek").then(Commands.argument("kwota", LongArgumentType.longArg(1, 1_000_000_000_000L))
					.executes(ctx -> {
						ServerPlayer p = ctx.getSource().getPlayerOrException();
						if (!RangiManager.isAdminPlayer(p)) {
							ctx.getSource().sendFailure(Component.literal("Tylko administrator może użyć /czek."));
							return 0;
						}
						long dollars = LongArgumentType.getLong(ctx, "kwota");
						give(p, makeCheck(dollars));
						p.sendSystemMessage(Component.literal("💵 Dostałeś czek na " + dollars + "$ (admin, bez opłaty)."), false);
						return Command.SINGLE_SUCCESS;
					})));
		});

		// prawy klik czekiem wpłaca pieniądze na konto
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
			ItemStack st = sp.getItemInHand(hand);
			long dollars = valueOf(st);
			if (dollars < 0) return InteractionResult.PASS;
			if (!Pieniadze.add(sp, dollars * 100L)) {
				sp.sendSystemMessage(Component.literal("Nie udało się wpłacić czeku, spróbuj ponownie."), true);
				return InteractionResult.FAIL;
			}
			st.shrink(1);
			sp.sendSystemMessage(Component.literal("💰 Wpłacono czek: +" + dollars + "$. Masz " + Pieniadze.format(sp) + "."), true);
			return InteractionResult.SUCCESS;
		});
	}
}
