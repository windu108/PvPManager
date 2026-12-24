package me.chancesd.pvpmanager.manager;

import me.chancesd.pvpmanager.PvPManager;
import me.chancesd.pvpmanager.setting.Conf;
import me.chancesd.sdutils.updater.BukkitUpdater;
import me.chancesd.sdutils.updater.SpigotUpdater;
import me.chancesd.sdutils.updater.Updater;
import me.chancesd.sdutils.updater.Updater.UpdateResult;
import me.chancesd.sdutils.updater.Updater.UpdateType;

public class UpdateManager {

	private final PvPManager plugin;
	private Updater updater;
	private String newVersion;
	private final String currentVersion;
	private boolean updateAvailable;

	public UpdateManager(final PvPManager plugin) {
		this.plugin = plugin;
		this.currentVersion = plugin.getDescription().getVersion();
	}

	// Only the explicit admin command checks upstream. Old Auto Update settings are ignored.
	public synchronized void checkForUpdates() {
		updateAvailable = false;
		newVersion = null;
		updater = null;
		if (!Conf.CHECK_UPDATES.asBool())
			return;

		updater = new BukkitUpdater(plugin, 63773, UpdateType.VERSION_CHECK).check();
		if (updater.getResult() != UpdateResult.UPDATE_AVAILABLE)
			updater = new SpigotUpdater(plugin, 845, UpdateType.VERSION_CHECK).check();
		updateAvailable = updater.getResult() == UpdateResult.UPDATE_AVAILABLE;
		if (updateAvailable)
			newVersion = updater.getLatestName();
	}

	public synchronized UpdateResult downloadUpdate() {
		checkForUpdates();
		if (updater == null)
			return UpdateResult.NO_UPDATE;
		if (!updateAvailable)
			return updater.getResult();
		return updater.downloadFile() ? UpdateResult.SUCCESS : UpdateResult.FAIL_DOWNLOAD;
	}

	public String getCurrentversion() {
		return currentVersion;
	}

	public String getNewVersion() {
		return newVersion;
	}

	public void setNewVersion(final String newVersion) {
		this.newVersion = newVersion;
	}

	public boolean hasUpdateAvailable() {
		return updateAvailable;
	}

	public void setUpdateAvailable(final boolean updateAvailable) {
		this.updateAvailable = updateAvailable;
	}

	public Updater getUpdater() {
		return updater;
	}

}
