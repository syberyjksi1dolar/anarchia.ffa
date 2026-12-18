package com.example.mymod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Chydro klatka: po trafieniu powstaje kula o średnicy 21 bloków na 15 sekund.
 * Powłoka kuli (ściany, podłoga, sufit i dach) jest z niebieskiej glazurowanej terakoty, a bloki-przeszkody
 * w środku zamieniają się w jasnoniebieską terakotę.
 *
 * Zasady wewnątrz kuli:
 *  - każdy może niszczyć bloki w środku (ale nie powłokę),
 *  - właściciel może stawiać tylko zwykłe pajęczyny (działają normalnie),
 *  - nikt inny nie może niczego stawiać,
 *  - po 15 sekundach wszystkie podmienione bloki wracają do poprzednich.
 */
public final class ChydroKlatkaManager {
	public static final int DURATION_TICKS = 15 * 20; // 15 sekund

	private static final int DIAMETER = 21;                 // kula 21 x 21 x 21
	private static final double RADIUS = DIAMETER / 2.0;    // 10,5

	private static final List<Cage> CAGES = new ArrayList<>();
	private static final Map<UUID, Long> READY_AT = new java.util.HashMap<>();

	/** Zapamiętuje, kiedy wyrzutnia będzie znowu gotowa (do napisu „załadowana w X%”). */
	public static void markUsed(Player player, long readyAt) {
		READY_AT.put(player.getUUID(), readyAt);
	}

	/** Wystrzelona kula ognista, która po trafieniu zamieni się w klatkę. */
	private record Shot(ServerLevel level, LargeFireball fireball, UUID owner, Vec3 start) {
	}

	private static final List<Shot> SHOTS = new ArrayList<>();

	/** Zaczyna śledzić kulę. Gdy zniknie (trafi w coś), w tym miejscu powstanie klatka. */
	public static void trackShot(ServerLevel level, LargeFireball fireball, UUID owner) {
		SHOTS.add(new Shot(level, fireball, owner, fireball.position()));
	}

	private static final class Cage {
		final ServerLevel level;
		final UUID owner;
		final long expiresAt;
		final int minX, maxX, minY, maxY, minZ, maxZ;
		final double cx, cy, cz;
		final Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
		final List<BlockPos> walls = new ArrayList<>(); // szkło do odbudowy po wybuchach

		Cage(ServerLevel level, UUID owner, long expiresAt, int minX, int maxX, int minY, int maxY, int minZ, int maxZ,
				double cx, double cy, double cz) {
			this.cx = cx;
			this.cy = cy;
			this.cz = cz;
			this.level = level;
			this.owner = owner;
			this.expiresAt = expiresAt;
			this.minX = minX;
			this.maxX = maxX;
			this.minY = minY;
			this.maxY = maxY;
			this.minZ = minZ;
			this.maxZ = maxZ;
		}

		double dist(BlockPos p) {
			double dx = p.getX() + 0.5 - cx;
			double dy = p.getY() + 0.5 - cy;
			double dz = p.getZ() + 0.5 - cz;
			return Math.sqrt(dx * dx + dy * dy + dz * dz);
		}

		/** Czy blok leży w kuli (powłoka + wnętrze). */
		boolean contains(BlockPos p) {
			return dist(p) <= RADIUS;
		}

		/** Powłoka kuli (ściany, podłoga, sufit i dach): zewnętrzna warstwa o grubości 1 bloku. */
		boolean isWallOrCeiling(BlockPos p) {
			double d = dist(p);
			return d <= RADIUS && d > RADIUS - 1.0;
		}
	}

	private ChydroKlatkaManager() {
	}

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			showCharge(server);
			tick();
		});
		// Przy wyłączaniu serwera przywracamy świat od razu, żeby nic nie zostało.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> restoreAll());

		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> canBreak(level, player, pos));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> onUseBlock(player, level, hand, hit));
	}

	/** Czy dany punkt leży wewnątrz aktywnej chydro klatki (boty nie używają tam pereł ani pajęczyn). */
	public static boolean isCaged(ServerLevel level, BlockPos p) {
		for (Cage c : CAGES) {
			if (c.level == level && c.contains(p)) return true;
		}
		return false;
	}

	public static void trap(ServerLevel level, BlockPos center, UUID owner) {
		int r = DIAMETER / 2; // 10
		Cage cage = new Cage(level, owner, level.getGameTime() + DURATION_TICKS,
				center.getX() - r, center.getX() + r,
				center.getY() - r, center.getY() + r,
				center.getZ() - r, center.getZ() + r,
				center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5);

		BlockState inner = Blocks.LIGHT_BLUE_TERRACOTTA.defaultBlockState();
		BlockState shell = Blocks.BLUE_GLAZED_TERRACOTTA.defaultBlockState();

		for (int x = cage.minX; x <= cage.maxX; x++) {
			for (int z = cage.minZ; z <= cage.maxZ; z++) {
				for (int y = cage.minY; y <= cage.maxY; y++) {
					BlockPos pos = new BlockPos(x, y, z);
					if (!level.isInWorldBounds(pos) || !cage.contains(pos)) {
						continue;
					}

					boolean wallOrCeiling = cage.isWallOrCeiling(pos);
					BlockState old = level.getBlockState(pos);

					BlockState replacement;
					if (wallOrCeiling) {
						replacement = shell;   // powłoka: niebieska glazurowana terakota
					} else if (!old.isAir()) {
						replacement = inner;   // wnętrze: przeszkody to jasnoniebieska terakota
					} else {
						continue;
					}

					// Nie ruszamy: bloków z zawartością (skrzynie itp.), bloków nie do zniszczenia
					// (bedrock itd.) ani bloków, które już są właściwe.
					if (old.is(replacement.getBlock())
							|| level.getBlockEntity(pos) != null
							|| old.getDestroySpeed(level, pos) < 0) {
						continue;
					}

					cage.originals.put(pos, old);
					if (wallOrCeiling) {
						cage.walls.add(pos);
					}
					// Flaga UPDATE_CLIENTS: bez aktualizacji sąsiadów, żeby pochodnie, drabiny
					// i inne nie wypadały podczas podmiany.
					level.setBlock(pos, replacement, Block.UPDATE_CLIENTS);
				}
			}
		}

		CAGES.add(cage);
	}

	private static Cage findCage(Level level, BlockPos pos) {
		for (Cage cage : CAGES) {
			if (cage.level == level && cage.contains(pos)) {
				return cage;
			}
		}
		return null;
	}

	/** Niszczenie bloków: każdy może kopać w środku, ale nie powłokę kuli. */
	private static boolean canBreak(Level level, Player player, BlockPos pos) {
		Cage cage = findCage(level, pos);
		if (cage == null) {
			return true;
		}
		return !cage.isWallOrCeiling(pos);
	}

	/** Stawianie bloków wewnątrz klatki: tylko właściciel i tylko pajęczyny. */
	private static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (level.isClientSide()) {
			return InteractionResult.PASS;
		}

		ItemStack stack = player.getItemInHand(hand);
		if (!(stack.getItem() instanceof BlockItem)) {
			return InteractionResult.PASS;
		}

		BlockPlaceContext context = new BlockPlaceContext(player, hand, stack, hit);
		BlockPos placePos = context.getClickedPos();
		Cage cage = findCage(level, placePos);
		if (cage == null) {
			return InteractionResult.PASS;
		}

		boolean isOwner = cage.owner.equals(player.getUUID());
		if (isOwner && stack.is(Items.COBWEB) && !cage.isWallOrCeiling(placePos)) {
			// Zwykła pajęczyna, stawiana normalnie (działa jak w grze).
			return InteractionResult.PASS;
		}

		// Każdy inny blok: odmowa, a blok zostaje w ekwipunku (wymuszamy odświeżenie ekwipunku u gracza).
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.containerMenu.sendAllDataToRemote();
		}
		return InteractionResult.FAIL;
	}

	private static void tick() {
		Iterator<Shot> shots = SHOTS.iterator();
		while (shots.hasNext()) {
			Shot shot = shots.next();
			if (shot.fireball().isRemoved()) {
				// Kula trafiła: klatka powstaje w miejscu trafienia.
				trap(shot.level(), BlockPos.containing(shot.fireball().position()), shot.owner());
				shots.remove();
			} else if (shot.fireball().position().distanceTo(shot.start()) > ChydroKlatkaItem.RANGE) {
				// Za daleko i nic nie trafiła: kula znika, klatki nie ma.
				shot.fireball().discard();
				shots.remove();
			}
		}

		Iterator<Cage> it = CAGES.iterator();
		while (it.hasNext()) {
			Cage cage = it.next();
			// Wybuchy (creeper, TNT itd.) nie rozwalają powłoki: zepsute od razu odbudowujemy.
			for (BlockPos wall : cage.walls) {
				if (!cage.level.getBlockState(wall).is(Blocks.BLUE_GLAZED_TERRACOTTA)) {
					cage.level.setBlock(wall, Blocks.BLUE_GLAZED_TERRACOTTA.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
			if (cage.level.getGameTime() >= cage.expiresAt) {
				restore(cage);
				it.remove();
			}
		}
	}

	/** W ręce: napis „Wyrzutnia załadowana w X%” (co 5 tyków) wg stanu cooldownu. */
	private static void showCharge(net.minecraft.server.MinecraftServer server) {
		if (server.getTickCount() % 5 != 0) {
			return;
		}
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (!p.getMainHandItem().is(ModItems.CHYDRO_KLATKA)) {
				continue;
			}
			long now = p.level().getGameTime();
			Long ready = READY_AT.get(p.getUUID());
			double pct = 100.0;
			if (ready != null && ready > now) {
				pct = 100.0 * (1.0 - (double) (ready - now) / ChydroKlatkaItem.COOLDOWN_TICKS);
			}
			p.displayClientMessage(net.minecraft.network.chat.Component.literal("Wyrzutnia załadowana w ")
					.withStyle(net.minecraft.ChatFormatting.WHITE)
					.append(net.minecraft.network.chat.Component.literal(String.format("%.2f%%", pct)).withStyle(net.minecraft.ChatFormatting.AQUA)), true);
		}
	}

	private static void restoreAll() {
		SHOTS.clear();
		for (Cage cage : CAGES) {
			restore(cage);
		}
		CAGES.clear();
	}

	private static void restore(Cage cage) {
		for (Map.Entry<BlockPos, BlockState> entry : cage.originals.entrySet()) {
			BlockPos pos = entry.getKey();
			// Przywracamy tylko tam, gdzie nadal jest terakota kuli,
			// żeby nie nadpisać czegoś, co ktoś w międzyczasie postawił.
			BlockState now = cage.level.getBlockState(pos);
			if (now.is(Blocks.LIGHT_BLUE_TERRACOTTA) || now.is(Blocks.BLUE_GLAZED_TERRACOTTA)) {
				cage.level.setBlock(pos, entry.getValue(), Block.UPDATE_CLIENTS);
			}
		}
	}
}
