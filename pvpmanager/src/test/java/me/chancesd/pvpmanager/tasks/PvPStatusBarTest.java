package me.chancesd.pvpmanager.tasks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.boss.KeyedBossBar;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wither;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import me.chancesd.pvpmanager.InstanceCreator;
import me.chancesd.pvpmanager.PluginSetup;
import me.chancesd.pvpmanager.player.CombatPlayer;
import me.chancesd.pvpmanager.player.UntagReason;
import me.chancesd.pvpmanager.setting.Conf;

@ExtendWith(InstanceCreator.class)
class PvPStatusBarTest {

	private final BossBar bar = mock(BossBar.class);
	private final BukkitTask task = mock(BukkitTask.class);
	private final List<KeyedBossBar> otherBars = new ArrayList<>();
	private MockedStatic<Bukkit> bukkit;
	private Player player;
	private CombatPlayer combatPlayer;
	private Runnable second;

	@BeforeEach
	void setup() {
		final PluginSetup setup = InstanceCreator.getPt();
		player = setup.createPlayer("StatusTest");
		combatPlayer = new CombatPlayer(player, setup.getPlugin());
		final BukkitScheduler scheduler = mock(BukkitScheduler.class);
		when(scheduler.runTaskTimer(any(Plugin.class), any(Runnable.class), eq(20L), eq(20L))).thenReturn(task);
		bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS);
		bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
		bukkit.when(Bukkit::getBossBars).thenAnswer(invocation -> otherBars.iterator());
		bukkit.when(() -> Bukkit.createBossBar(Conf.STATUS_BAR_ON.asString(), BarColor.RED, BarStyle.SOLID)).thenReturn(bar);
		bukkit.when(() -> Bukkit.createBossBar(Conf.STATUS_BAR_OFF.asString(), BarColor.GREEN, BarStyle.SOLID)).thenReturn(bar);
		combatPlayer.updateStatusBar();
		verify(bar, never()).addPlayer(player);
		combatPlayer.markLoaded();
		combatPlayer.updateStatusBar();
		final ArgumentCaptor<Runnable> scheduled = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskTimer(any(Plugin.class), scheduled.capture(), eq(20L), eq(20L));
		second = scheduled.getValue();
	}

	@AfterEach
	void cleanup() {
		bukkit.close();
	}

	@Test
	void alternatesEveryTenSecondsAndReflectsTogglesImmediately() {
		assertEquals("PVP ON - /pvp to change", ChatColor.stripColor(Conf.STATUS_BAR_ON.asString()));
		assertEquals("PVP OFF - /pvp to change", ChatColor.stripColor(Conf.STATUS_BAR_OFF.asString()));
		assertEquals("Playing Community SMP on Pickcraft", ChatColor.stripColor(Conf.STATUS_BAR_SERVER.asString()));
		bukkit.verify(() -> Bukkit.createBossBar(Conf.STATUS_BAR_ON.asString(), BarColor.RED, BarStyle.SOLID));
		for (int i = 0; i < 9; i++)
			second.run();
		verify(bar, never()).setTitle(anyString());
		second.run();
		verify(bar).setTitle(Conf.STATUS_BAR_SERVER.asString());
		combatPlayer.setPvP(false);
		verify(bar).setTitle(Conf.STATUS_BAR_OFF.asString());
		verify(bar).setColor(BarColor.GREEN);
		for (int i = 0; i < 20; i++)
			second.run();
		verify(bar, times(2)).setTitle(Conf.STATUS_BAR_SERVER.asString());
		verify(bar, times(2)).setTitle(Conf.STATUS_BAR_OFF.asString());
		verify(bar).addPlayer(player);
	}

	@Test
	void yieldsToCombatAndOtherVisibleBarsThenRestoresStatus() {
		combatPlayer.tag(true, combatPlayer);
		verify(bar).removePlayer(player);
		second.run();
		verify(bar).addPlayer(player);
		final KeyedBossBar other = mock(KeyedBossBar.class);
		when(other.isVisible()).thenReturn(true);
		when(other.getPlayers()).thenReturn(List.of(player));
		otherBars.add(other);
		combatPlayer.untag(UntagReason.TIME_EXPIRED);
		second.run();
		verify(bar).addPlayer(player);
		verify(other, never()).removePlayer(player);
		when(other.isVisible()).thenReturn(false);
		second.run();
		verify(bar, times(2)).addPlayer(player);
	}

	@Test
	void waitsOnlyForWitherBarsVisibleToThisPlayer() {
		final Wither wither = mock(Wither.class);
		final BossBar boss = mock(BossBar.class);
		when(wither.getBossBar()).thenReturn(boss);
		when(boss.isVisible()).thenReturn(true);
		combatPlayer.getTrackedWithers().add(wither);
		second.run();
		verify(bar, never()).removePlayer(player);
		when(boss.getPlayers()).thenReturn(List.of(player));
		second.run();
		verify(bar).removePlayer(player);
		combatPlayer.getTrackedWithers().remove(wither);
		second.run();
		verify(bar, times(2)).addPlayer(player);
	}

	@Test
	void waitsForNewPlayerProtectionToFinish() {
		try {
			combatPlayer.setNewbie(true, 60000);
			second.run();
			verify(bar).removePlayer(player);
			combatPlayer.setPvP(false);
			for (int i = 0; i < 12; i++)
				second.run();
			verify(bar).addPlayer(player);
		} finally {
			combatPlayer.setNewbie(false);
		}
		second.run();
		bukkit.verify(() -> Bukkit.createBossBar(Conf.STATUS_BAR_OFF.asString(), BarColor.GREEN, BarStyle.SOLID));
		verify(bar, times(2)).addPlayer(player);
	}

	@Test
	void combatWithoutCountdownLeavesStatusVisible() {
		final boolean enabled = Conf.BOSS_BAR_ENABLED.asBool();
		try {
			Conf.BOSS_BAR_ENABLED.set(false);
			combatPlayer.tag(true, combatPlayer);
			second.run();
			verify(bar, never()).removePlayer(player);
		} finally {
			Conf.BOSS_BAR_ENABLED.set(enabled);
		}
	}

	@Test
	void worldChangesAndCleanupRemoveTheBarAndTimer() {
		final World survival = player.getWorld();
		final World lobby = mock(World.class);
		when(lobby.getName()).thenReturn("Lobby");
		when(player.getWorld()).thenReturn(lobby);
		final var worlds = InstanceCreator.getPt().getPlugin().getWorldManager();
		combatPlayer.setCombatWorld(worlds.getWorld(lobby));
		combatPlayer.updateStatusBar();
		verify(bar).removePlayer(player);
		verify(task).cancel();
		when(player.getWorld()).thenReturn(survival);
		combatPlayer.setCombatWorld(worlds.getWorld(survival));
		combatPlayer.updateStatusBar();
		combatPlayer.updateStatusBar();
		verify(bar, times(2)).addPlayer(player);
		combatPlayer.cleanForRemoval();
		verify(bar, times(2)).removePlayer(player);
		verify(task, times(2)).cancel();
	}
}
