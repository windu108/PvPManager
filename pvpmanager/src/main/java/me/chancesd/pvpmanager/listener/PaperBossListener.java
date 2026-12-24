package me.chancesd.pvpmanager.listener;

import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import io.papermc.paper.event.player.PlayerUntrackEntityEvent;
import me.chancesd.pvpmanager.manager.PlayerManager;
import me.chancesd.pvpmanager.player.CombatPlayer;

/** Track only the withers a player can see, avoiding repeated entity scans. */
public final class PaperBossListener implements Listener {

	private final PlayerManager players;

	public PaperBossListener(final PlayerManager players) {
		this.players = players;
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onTrack(final PlayerTrackEntityEvent event) {
		if (event.getEntity() instanceof final Wither wither) {
			final CombatPlayer player = players.getUnchecked(event.getPlayer());
			if (player != null)
				player.getTrackedWithers().add(wither);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onUntrack(final PlayerUntrackEntityEvent event) {
		if (event.getEntity() instanceof final Wither wither) {
			final CombatPlayer player = players.getUnchecked(event.getPlayer());
			if (player != null)
				player.getTrackedWithers().remove(wither);
		}
	}
}
