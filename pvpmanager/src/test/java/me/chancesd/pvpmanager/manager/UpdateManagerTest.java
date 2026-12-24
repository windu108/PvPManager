package me.chancesd.pvpmanager.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.bukkit.Bukkit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import me.chancesd.pvpmanager.InstanceCreator;
import me.chancesd.pvpmanager.PvPManager;
import me.chancesd.pvpmanager.setting.Conf;
import me.chancesd.pvpmanager.setting.Lang;
import me.chancesd.sdutils.scheduler.ScheduleUtils;
import me.chancesd.sdutils.updater.BukkitUpdater;
import me.chancesd.sdutils.updater.SpigotUpdater;
import me.chancesd.sdutils.updater.Updater.UpdateResult;

@ExtendWith(InstanceCreator.class)
class UpdateManagerTest {

	private final PvPManager plugin = InstanceCreator.getPt().getPlugin();
	private final boolean originalSetting = Conf.CHECK_UPDATES.asBool();

	@AfterEach
	void restoreConfig() {
		Conf.CHECK_UPDATES.set(originalSetting);
	}

	@Test
	void defaultConfigDisablesUpstreamRequests() {
		assertFalse(Conf.CHECK_UPDATES.asBool());
		try (var bukkit = mockConstruction(BukkitUpdater.class); var spigot = mockConstruction(SpigotUpdater.class)) {
			final UpdateManager manager = new UpdateManager(plugin);
			manager.checkForUpdates();
			assertFalse(manager.hasUpdateAvailable());
			assertTrue(bukkit.constructed().isEmpty());
			assertTrue(spigot.constructed().isEmpty());
		}
	}

	@Test
	void legacyEnabledSettingDoesNotScheduleUpdatesOrSendNotices() {
		Conf.CHECK_UPDATES.set(true);
		try (var scheduler = mockStatic(ScheduleUtils.class); var messages = mockStatic(Lang.class); var server = mockStatic(Bukkit.class);
				var bukkit = mockConstruction(BukkitUpdater.class, (updater, context) -> {
					when(updater.check()).thenReturn(updater);
					when(updater.getResult()).thenReturn(UpdateResult.UPDATE_AVAILABLE);
					when(updater.downloadFile()).thenReturn(true);
				}); var spigot = mockConstruction(SpigotUpdater.class)) {
			final UpdateManager manager = new UpdateManager(plugin);
			scheduler.verifyNoInteractions();
			assertNull(manager.getUpdater());
			assertTrue(bukkit.constructed().isEmpty());
			assertTrue(spigot.constructed().isEmpty());

			manager.checkForUpdates();
			assertTrue(manager.hasUpdateAvailable());
			verify(bukkit.constructed().getFirst(), never()).downloadFile();
			assertEquals(UpdateResult.SUCCESS, manager.downloadUpdate());
			verify(bukkit.constructed().getLast()).downloadFile();
			messages.verifyNoInteractions();
			server.verifyNoInteractions();
		}
	}
}
