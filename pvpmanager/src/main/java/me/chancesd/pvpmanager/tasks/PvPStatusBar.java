package me.chancesd.pvpmanager.tasks;

import java.util.Iterator;

import org.bukkit.Bukkit;
import org.bukkit.Raid;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.boss.DragonBattle;
import org.bukkit.boss.KeyedBossBar;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wither;

import me.chancesd.pvpmanager.player.CombatPlayer;
import me.chancesd.pvpmanager.setting.Conf;
import me.chancesd.pvpmanager.utils.CombatUtils;
import me.chancesd.sdutils.scheduler.SDCancellableTask;
import me.chancesd.sdutils.scheduler.ScheduleUtils;
import me.chancesd.sdutils.utils.MCVersion;
import me.chancesd.sdutils.utils.Utils;

/** A per-player fallback bar. Countdown bars always take priority. */
public final class PvPStatusBar extends SDCancellableTask {

	private final CombatPlayer combatPlayer;
	private final Player player;
	private BossBar bar;
	private boolean serverMessage;
	private int seconds;

	public PvPStatusBar(final CombatPlayer combatPlayer) {
		this.combatPlayer = combatPlayer;
		this.player = combatPlayer.getPlayer();
		refresh();
		ScheduleUtils.runPlatformTaskTimer(this, player, 20L, 20L);
	}

	@Override
	public void run() {
		if (!canShow()) {
			hide();
		} else if (bar == null) {
			show(false);
		} else if (++seconds >= Math.max(1, Conf.STATUS_BAR_INTERVAL.asInt())) {
			show(!serverMessage);
		}
	}

	/** Return to the current status immediately after a toggle or countdown. */
	public void refresh() {
		if (canShow())
			show(false);
		else
			hide();
	}

	private boolean canShow() {
		if (!player.isOnline() || CombatUtils.isWorldExcluded(player.getWorld().getName()))
			return false;
		if (combatPlayer.isInCombat() && Conf.BOSS_BAR_ENABLED.asBool())
			return false;
		if (combatPlayer.getNewbieTask() != null && Conf.NEWBIE_BOSS_BAR_ENABLED.asBool())
			return false;
		return !hasOtherBar();
	}

	private boolean hasOtherBar() {
		// Paper exposes Adventure bars separately from Bukkit's registered bars.
		if (Utils.isPaper() && MCVersion.isAtLeast(MCVersion.V1_20_2) && player.activeBossBars().iterator().hasNext())
			return true;
		if (MCVersion.isAtLeast(MCVersion.V1_14)) {
			final Iterator<KeyedBossBar> bars = Bukkit.getBossBars();
			while (bars.hasNext()) {
				if (visibleToPlayer(bars.next()))
					return true;
			}
		}
		for (final Wither wither : combatPlayer.getTrackedWithers()) {
			if (visibleToPlayer(wither.getBossBar()))
				return true;
		}
		if (Utils.isPaper() && MCVersion.isAtLeast(MCVersion.V1_21_9) && !ScheduleUtils.isFolia()) {
			for (final Raid raid : player.getWorld().getRaids()) {
				if (visibleToPlayer(raid.getBossBar()))
					return true;
			}
		}
		if (MCVersion.isAtLeast(MCVersion.V1_16) && player.getWorld().getEnvironment() == World.Environment.THE_END) {
			final DragonBattle battle = player.getWorld().getEnderDragonBattle();
			if (battle != null && visibleToPlayer(battle.getBossBar()))
				return true;
		}
		return false;
	}

	private boolean visibleToPlayer(final BossBar other) {
		return other != null && other.isVisible() && other.getPlayers().contains(player);
	}

	private void show(final boolean announcement) {
		seconds = 0;
		serverMessage = announcement;
		final boolean enabled = combatPlayer.hasPvPEnabled();
		final String title = (announcement ? Conf.STATUS_BAR_SERVER : enabled ? Conf.STATUS_BAR_ON : Conf.STATUS_BAR_OFF).asString();
		final BarColor color = announcement ? BarColor.BLUE : enabled ? BarColor.RED : BarColor.GREEN;
		if (bar == null) {
			bar = Bukkit.createBossBar(title, color, BarStyle.SOLID);
			bar.addPlayer(player);
		} else {
			bar.setTitle(title);
			bar.setColor(color);
		}
	}

	private void hide() {
		if (bar != null) {
			bar.removePlayer(player);
			bar = null;
		}
	}

	@Override
	public void cancel() {
		super.cancel();
		hide();
	}
}
