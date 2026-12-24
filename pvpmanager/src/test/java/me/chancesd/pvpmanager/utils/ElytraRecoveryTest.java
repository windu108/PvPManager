package me.chancesd.pvpmanager.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.UnsafeValues;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import me.chancesd.pvpmanager.InstanceCreator;
import me.chancesd.pvpmanager.PluginSetup;
import me.chancesd.pvpmanager.command.PvP;
import me.chancesd.pvpmanager.setting.Lang;

@ExtendWith(InstanceCreator.class)
class ElytraRecoveryTest {

	private final Map<NamespacedKey, String> saved = new HashMap<>();
	private final PlayerInventory inventory = mock(PlayerInventory.class);
	private final ItemStack[] storage = new ItemStack[36];
	private final PluginCommand command = mock(PluginCommand.class);
	private Player player;
	private PvP pvp;
	private MockedStatic<Bukkit> bukkit;

	@SuppressWarnings("deprecation")
	@BeforeEach
	void setup() {
		final PluginSetup setup = InstanceCreator.getPt();
		player = setup.createPlayer("Owner");
		pvp = new PvP(command, setup.getPlugin().getPlayerManager());
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getChestplate()).thenReturn(new ItemStack(Material.ELYTRA));
		Arrays.fill(storage, new ItemStack(Material.STONE, 64));
		when(inventory.getStorageContents()).thenReturn(storage);

		// Use Spigot's ItemStack YAML codec with a per-player persistent data container.
		final PersistentDataContainer data = mock(PersistentDataContainer.class);
		when(player.getPersistentDataContainer()).thenReturn(data);
		doAnswer(call -> saved.put(call.getArgument(0), call.getArgument(2))).when(data)
				.set(any(), eq(PersistentDataType.STRING), anyString());
		when(data.has(any(), eq(PersistentDataType.STRING))).thenAnswer(call -> saved.containsKey(call.getArgument(0)));
		when(data.get(any(), eq(PersistentDataType.STRING))).thenAnswer(call -> saved.get(call.getArgument(0)));
		doAnswer(call -> saved.remove(call.getArgument(0))).when(data).remove(any());
		final UnsafeValues unsafe = mock(UnsafeValues.class);
		when(unsafe.getMaterial("ELYTRA", 0)).thenReturn(Material.ELYTRA);
		final ItemFactory factory = mock(ItemFactory.class);
		when(factory.equals(null, null)).thenReturn(true);
		bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS);
		bukkit.when(Bukkit::getUnsafe).thenReturn(unsafe);
		bukkit.when(Bukkit::getItemFactory).thenReturn(factory);
	}

	@AfterEach
	void cleanup() {
		bukkit.close();
	}

	private void retrieve() {
		pvp.onCommand(player, command, "pvp", new String[] { "retrieveelytra" });
	}

	@Test
	void fullInventoryKeepsClaimUntilOneSuccessfulDelivery() {
		CombatUtils.removeElytra(player);
		verify(inventory).setChestplate(null);
		verify(player.getWorld(), never()).dropItemNaturally(any(), any());
		verify(player).sendMessage(Lang.ELYTRA_SAVED.msg());
		assertTrue(Lang.ELYTRA_SAVED.msg().contains("/pvp retrieveelytra"));
		assertEquals(1, saved.size());
		retrieve();
		verify(player).sendMessage(Lang.ELYTRA_FULL.msg());
		verify(inventory, never()).setItem(anyInt(), any());
		assertEquals(1, saved.size());

		storage[7] = null;
		retrieve();
		assertTrue(saved.isEmpty());
		retrieve();
		verify(player).sendMessage(Lang.ELYTRA_RETRIEVED.msg());
		verify(player).sendMessage(Lang.ELYTRA_NONE.msg());
		final ArgumentCaptor<ItemStack> item = ArgumentCaptor.forClass(ItemStack.class);
		verify(inventory).setItem(eq(7), item.capture());
		assertEquals(Material.ELYTRA, item.getValue().getType());
		assertEquals(1, item.getValue().getAmount());
	}

	@Test
	void onlyFullInventoryReplacesExistingClaim() {
		CombatUtils.removeElytra(player);
		final NamespacedKey key = saved.keySet().iterator().next();
		saved.put(key, "previous item");
		storage[2] = null;
		CombatUtils.removeElytra(player);
		verify(inventory).setItem(eq(2), any(ItemStack.class));
		assertEquals("previous item", saved.get(key));
		storage[2] = new ItemStack(Material.STONE);
		CombatUtils.removeElytra(player);
		assertEquals(1, saved.size());
		assertTrue(saved.get(key).contains("ELYTRA"));
	}

	@Test
	void nestedClaimDuringDeliveryCannotGrantAnotherItem() {
		CombatUtils.removeElytra(player);
		storage[4] = null;
		storage[5] = null;
		doAnswer(call -> {
			storage[4] = call.getArgument(1);
			retrieve();
			return null;
		}).when(inventory).setItem(eq(4), any());
		retrieve();
		verify(inventory).setItem(eq(4), any());
		verify(inventory, never()).setItem(eq(5), any());
		verify(player).sendMessage(Lang.ELYTRA_RETRIEVED.msg());
		assertTrue(saved.isEmpty());
	}

	@Test
	void failedSaveRestoresTheEquippedItem() {
		final PersistentDataContainer data = player.getPersistentDataContainer();
		doThrow(new IllegalStateException("Storage unavailable")).when(data)
				.set(any(), eq(PersistentDataType.STRING), anyString());
		CombatUtils.removeElytra(player);
		final ArgumentCaptor<ItemStack> item = ArgumentCaptor.forClass(ItemStack.class);
		verify(inventory, times(2)).setChestplate(item.capture());
		assertEquals(Material.ELYTRA, item.getValue().getType());
		assertTrue(saved.isEmpty());
		verify(player).sendMessage(Lang.ELYTRA_ERROR.msg());
	}

	@Test
	void failedDeliveryRestoresClaim() {
		CombatUtils.removeElytra(player);
		storage[3] = null;
		doThrow(new IllegalStateException("Unavailable slot")).doNothing().when(inventory).setItem(eq(3), any());
		retrieve();
		assertEquals(1, saved.size());
		retrieve();
		assertTrue(saved.isEmpty());
		verify(player).sendMessage(Lang.ELYTRA_RETRIEVED.msg());
	}

	@Test
	void retrievalIsSelfOnlyAndCannotBypassTogglePermissions() {
		CombatUtils.removeElytra(player);
		final Player other = InstanceCreator.getPt().createPlayer("Other");
		when(other.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
		pvp.onCommand(other, command, "pvp", new String[] { "retrieveelytra" });
		verify(other).sendMessage(Lang.ELYTRA_NONE.msg());
		pvp.onCommand(player, command, "pvp", new String[0]);
		verify(player).sendMessage(Lang.ERROR_PERMISSION.msg());
		assertFalse(pvp.hasPermission(player));
	}

	@Test
	void disabledWorldHidesRetrievalAndKeepsItemUntilReturnToEnabledWorld() {
		CombatUtils.removeElytra(player);
		final Map<NamespacedKey, String> before = Map.copyOf(saved);
		storage[9] = null;
		final World enabled = player.getWorld();
		final World lobby = mock(World.class);
		when(lobby.getName()).thenReturn("Lobby");
		when(player.getWorld()).thenReturn(lobby);
		assertFalse(pvp.onTabComplete(player, command, "pvp", new String[] { "retr" }).contains("retrieveelytra"));
		retrieve();
		verify(player).sendMessage(Lang.ELYTRA_WRONG_WORLD.msg());
		verify(inventory, never()).setItem(anyInt(), any());
		assertEquals(before, saved);

		when(player.getWorld()).thenReturn(enabled);
		assertTrue(pvp.onTabComplete(player, command, "pvp", new String[] { "retr" }).contains("retrieveelytra"));
		retrieve();
		verify(inventory).setItem(eq(9), any(ItemStack.class));
		assertTrue(saved.isEmpty());
	}
}
