package me.chancesd.pvpmanager.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import me.chancesd.pvpmanager.InstanceCreator;
import me.chancesd.pvpmanager.PvPManager;
import me.chancesd.pvpmanager.setting.Conf;
import me.chancesd.pvpmanager.utils.CombatUtils;

@ExtendWith(InstanceCreator.class)
class WorldListMigrationTest {

	private PvPManager plugin;
	private Path config;
	private String original;

	@BeforeEach
	void setup() throws IOException {
		plugin = InstanceCreator.getPt().getPlugin();
		config = plugin.getDataFolder().toPath().resolve("config.yml");
		original = Files.readString(config);
	}

	@AfterEach
	void restore() throws IOException {
		Files.writeString(config, original);
		new ConfigManager(plugin);
	}

	@Test
	void migratingStockConfigMatchesFreshInstall() throws IOException {
		final int start = original.indexOf("  # PvPManager runs only");
		final int end = original.indexOf("\n\n", start);
		final String previous = "  # List of worlds where PvPManager will have no effect\n"
				+ "  World Exclusions:\n    - 'example'";
		Files.writeString(config, original.substring(0, start) + previous + original.substring(end));
		new ConfigManager(plugin);
		assertEquals(original, Files.readString(config));
	}

	@Test
	void replacesOnlyOldWorldListAndKeepsLaterEdits() throws IOException {
		final String prefix = "# Custom header\r\nGeneral Settings:\r\n  Locale: 'DE'  # keep me\r\n";
		final String suffix = "  # My settings\r\n  Use Scoreboard Teams: false\r\n\r\n"
				+ "Other Plugin:\r\n  World Exclusions: ['untouched']\r\n"
				+ "Player Kills:\r\n  WorldGuard Exclusions: [spawn]\r\n"
				+ "Config Version: " + plugin.getConfig().getInt("Config Version");
		Files.writeString(config, prefix + "  # List of worlds where PvPManager will have no effect\r\n"
				+ "  World Exclusions:\r\n  - Lobby\r\n  - Arena\r\n" + suffix);
		new ConfigManager(plugin);

		final String migrated = Files.readString(config);
		assertTrue(migrated.startsWith(prefix));
		assertTrue(migrated.endsWith(suffix));
		assertFalse(migrated.contains("will have no effect"));
		assertFalse(plugin.getConfig().isSet("General Settings.World Exclusions"));
		assertEquals(Set.of("Survival7", "Survival7_nether", "Survival7_the_end"), Conf.ENABLED_WORLDS.asSet());
		assertTrue(CombatUtils.isWorldExcluded("Lobby"));
		assertTrue(CombatUtils.isWorldExcluded("Arena"));
		assertTrue(CombatUtils.isWorldExcluded("survival7"));
		assertFalse(CombatUtils.isWorldExcluded("Survival7_nether"));
		assertTrue(Conf.STATUS_BAR_ENABLED.asBool());
		assertEquals(10, Conf.STATUS_BAR_INTERVAL.asInt());

		final String edited = migrated.replace("    - 'Survival7'\r\n", "    - 'exampleArena'\r\n");
		Files.writeString(config, edited);
		new ConfigManager(plugin);
		assertEquals(edited, Files.readString(config));
		assertFalse(CombatUtils.isWorldExcluded("exampleArena"));
		assertTrue(CombatUtils.isWorldExcluded("Survival7"));
	}

	@Test
	void existingEmptyListWinsOverLegacyList() throws IOException {
		final String legacy = "  World Exclusions: [Lobby, Arena]\n";
		final String edited = original.replace("General Settings:\n", "General Settings:\n" + legacy)
				.replaceFirst("  Enabled Worlds:\\n(    - [^\\n]+\\n)+", "  Enabled Worlds: []\n");
		Files.writeString(config, edited);
		new ConfigManager(plugin);

		assertEquals(edited.replace(legacy, ""), Files.readString(config));
		assertTrue(Conf.ENABLED_WORLDS.asSet().isEmpty());
		assertTrue(CombatUtils.isWorldExcluded("Survival7"));
		assertTrue(CombatUtils.isWorldExcluded("Lobby"));
	}
}
