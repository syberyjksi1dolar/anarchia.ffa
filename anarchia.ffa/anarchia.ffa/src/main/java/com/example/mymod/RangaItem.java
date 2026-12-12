package com.example.mymod;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Przedmiot rangi: prawy klik nadaje rangę, a na środku ekranu wszystkich pojawia się napis. */
public class RangaItem extends Item {
	private final String rank;
	private final int days;

	public RangaItem(Properties properties, String rank) {
		this(properties, rank, 0);
	}

	/** {@code days} &gt; 0: ranga czasowa (wygasa po tylu dniach). */
	public RangaItem(Properties properties, String rank, int days) {
		super(properties);
		this.rank = rank;
		this.days = days;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		ItemStack stack = player.getItemInHand(hand);
		if (RangiManager.claimRank(sp, rank, days)) {
			stack.shrink(1);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.FAIL;
	}
}
