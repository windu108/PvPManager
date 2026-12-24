package me.chancesd.pvpmanager.manager;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.yaml.snakeyaml.DumperOptions.FlowStyle;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;

import me.chancesd.pvpmanager.setting.conf.ConfSection;

final class WorldListMigration {

	private static final String OLD_COMMENT = "# List of worlds where PvPManager will have no effect";

	private WorldListMigration() {
	}

	static boolean migrate(final Path file, final List<String> defaults) throws IOException {
		final Path target = file.toRealPath();
		final String original = Files.readString(target);
		if (!original.contains("World Exclusions"))
			return false;

		// Use YAML locations to edit only the old setting, preserving unrelated comments and formatting.
		final Yaml yaml = new Yaml();
		final NodeTuple general = entry(yaml.compose(new StringReader(original)), ConfSection.GENERAL);
		if (general == null || !(general.getValueNode() instanceof final MappingNode settings))
			return false;
		final NodeTuple old = entry(settings, "World Exclusions");
		if (old == null)
			return false;
		if (settings.getFlowStyle() != FlowStyle.BLOCK || old.getValueNode() instanceof MappingNode)
			throw new IOException("Expected a World Exclusions list under General Settings");

		final String updated = replaceList(original, old, entry(settings, "Enabled Worlds") == null ? defaults : List.of());
		yaml.compose(new StringReader(updated));
		final Path temp = Files.createTempFile(target.getParent(), "config-", ".tmp");
		try {
			Files.copy(target, temp, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
			Files.writeString(temp, updated);
			Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
		return true;
	}

	private static String replaceList(final String original, final NodeTuple old, final List<String> defaults) throws IOException {
		final List<String> lines = new ArrayList<>(Arrays.asList(original.split("(?<=\n)", -1)));
		int start = old.getKeyNode().getStartMark().getLine();
		final String indent = " ".repeat(old.getKeyNode().getStartMark().getColumn());
		Node last = old.getValueNode();
		if (last instanceof final SequenceNode list && list.getFlowStyle() == FlowStyle.BLOCK) {
			// A block sequence's own end mark includes the comments before the next key.
			last = list.getValue().getLast();
		}
		final int end = last.getEndMark().getLine() - (last.getEndMark().getColumn() == 0 ? 1 : 0);
		if (end < start || end >= lines.size())
			throw new IOException("Could not identify the end of World Exclusions");
		final String newline = lines.get(start).endsWith("\r\n") ? "\r\n" : "\n";
		final boolean terminated = lines.get(end).endsWith("\n");
		if (start > 0 && lines.get(start - 1).strip().equals(OLD_COMMENT))
			start--;
		lines.subList(start, end + 1).clear();
		if (!defaults.isEmpty()) {
			final StringBuilder block = new StringBuilder(indent)
					.append("# PvPManager runs only in these worlds. Add one exact world name per line, or use [] to disable it everywhere.")
					.append(newline).append(indent).append("Enabled Worlds:");
			for (final String world : defaults)
				block.append(newline).append(indent).append("  - '").append(world.replace("'", "''")).append("'");
			lines.add(start, terminated ? block.append(newline).toString() : block.toString());
		}

		return String.join("", lines);
	}

	private static NodeTuple entry(final Node parent, final String key) {
		if (parent instanceof final MappingNode mapping) {
			for (final NodeTuple entry : mapping.getValue()) {
				if (entry.getKeyNode() instanceof final ScalarNode name && name.getValue().equals(key))
					return entry;
			}
		}
		return null;
	}
}
