package me.chancesd.pvpmanager.utils;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import me.chancesd.pvpmanager.PvPManager;
import me.chancesd.pvpmanager.setting.Lang;
import me.chancesd.sdutils.utils.Log;
import me.chancesd.sdutils.utils.MCVersion;
import me.chancesd.sdutils.utils.Utils;

public final class ElytraRecovery {

	private static final Set<UUID> TRANSFERRING = ConcurrentHashMap.newKeySet();
	// Servers before 1.14 have no player persistent data container.
	private static final Map<UUID, ItemStack> LEGACY_ITEMS = new ConcurrentHashMap<>();

	private ElytraRecovery() {
	}

	private static int freeStorageSlot(final PlayerInventory inventory) {
		// Only the hotbar and main storage can receive a recovered item, never armor or offhand.
		final ItemStack[] storage = inventory.getStorageContents();
		for (int i = 0; i < storage.length; i++) {
			if (storage[i] == null || storage[i].getType() == Material.AIR)
				return i;
		}
		return -1;
	}

	static void unequip(final Player player) {
		final UUID id = player.getUniqueId();
		if (!TRANSFERRING.add(id))
			return;
		try {
			final PlayerInventory inventory = player.getInventory();
			final ItemStack equipped = inventory.getChestplate();
			if (equipped == null || equipped.getType() != Material.ELYTRA)
				return;

			final ItemStack elytra = equipped.clone();
			final int slot = freeStorageSlot(inventory);
			inventory.setChestplate(null);
			try {
				if (slot >= 0)
					inventory.setItem(slot, elytra);
				else
					setStored(player, elytra);
			} catch (final RuntimeException e) {
				inventory.setChestplate(elytra);
				throw e;
			}
			if (slot < 0)
				player.sendMessage(Lang.ELYTRA_SAVED.msg());
		} catch (final RuntimeException e) {
			Log.severe("Could not unequip elytra for " + id, e);
			player.sendMessage(Lang.ELYTRA_ERROR.msg());
		} finally {
			TRANSFERRING.remove(id);
		}
	}

	public static void retrieve(final Player player) {
		if (CombatUtils.isWorldExcluded(player.getWorld().getName())) {
			player.sendMessage(Lang.ELYTRA_WRONG_WORLD.msg());
			return;
		}
		final UUID id = player.getUniqueId();
		if (!TRANSFERRING.add(id))
			return;
		try {
			final ItemStack elytra = MCVersion.isAtLeast(MCVersion.V1_14) ? PersistentElytra.read(player) : LEGACY_ITEMS.get(id);
			if (elytra == null) {
				player.sendMessage(Lang.ELYTRA_NONE.msg());
				return;
			}
			final PlayerInventory inventory = player.getInventory();
			final int slot = freeStorageSlot(inventory);
			if (slot < 0) {
				player.sendMessage(Lang.ELYTRA_FULL.msg());
				return;
			}

			// Consume the claim before delivery. A single empty slot avoids partial addItem transfers.
			setStored(player, null);
			try {
				inventory.setItem(slot, elytra);
			} catch (final RuntimeException e) {
				setStored(player, elytra);
				throw e;
			}
			player.sendMessage(Lang.ELYTRA_RETRIEVED.msg());
		} catch (final InvalidConfigurationException | RuntimeException e) {
			Log.severe("Could not retrieve elytra for " + id, e);
			player.sendMessage(Lang.ELYTRA_ERROR.msg());
		} finally {
			TRANSFERRING.remove(id);
		}
	}

	private static void setStored(final Player player, final ItemStack elytra) {
		if (MCVersion.isAtLeast(MCVersion.V1_14))
			PersistentElytra.write(player, elytra);
		else if (elytra == null)
			LEGACY_ITEMS.remove(player.getUniqueId());
		else
			LEGACY_ITEMS.put(player.getUniqueId(), elytra);
	}

	// Keep the claim in the same player save as the inventory. One key replaces any older claim.
	private static final class PersistentElytra {
		private static final NamespacedKey KEY = new NamespacedKey(PvPManager.getInstance(), "pending_elytra");

		private static void write(final Player player, final ItemStack elytra) {
			final PersistentDataContainer data = player.getPersistentDataContainer();
			if (elytra == null) {
				data.remove(KEY);
			} else if (Utils.isPaper() && MCVersion.isAtLeast(MCVersion.V1_18)) {
				data.set(KEY, PersistentDataType.BYTE_ARRAY, elytra.serializeAsBytes());
			} else {
				final YamlConfiguration item = new YamlConfiguration();
				item.set("elytra", elytra);
				data.set(KEY, PersistentDataType.STRING, item.saveToString());
			}
		}

		private static ItemStack read(final Player player) throws InvalidConfigurationException {
			final PersistentDataContainer data = player.getPersistentDataContainer();
			final ItemStack item;
			if (data.has(KEY, PersistentDataType.BYTE_ARRAY)) {
				if (!Utils.isPaper() || MCVersion.isLowerThan(MCVersion.V1_18))
					throw new IllegalStateException("Reading this saved elytra requires Paper");
				item = ItemStack.deserializeBytes(data.get(KEY, PersistentDataType.BYTE_ARRAY));
			} else if (data.has(KEY, PersistentDataType.STRING)) {
				final YamlConfiguration yaml = new YamlConfiguration();
				yaml.loadFromString(data.get(KEY, PersistentDataType.STRING));
				item = yaml.getItemStack("elytra");
			} else {
				return null;
			}
			if (item == null || item.getType() != Material.ELYTRA || item.getAmount() <= 0)
				throw new IllegalStateException("Invalid saved elytra");
			return item;
		}
	}
}
