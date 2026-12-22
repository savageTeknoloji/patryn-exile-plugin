package com.patrynexile;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("patrynexile")
public interface PatrynExileConfig extends Config
{
	@ConfigItem(
			keyName = "showCodeword",
			name = "Show event codeword",
			description = "Draws the event codeword on screen so screenshots can be verified",
			position = 1
	)
	default boolean showCodeword()
	{
		return true;
	}

	@ConfigItem(
			keyName = "codeword",
			name = "Codeword",
			description = "The current event codeword (this will come from the server later)",
			position = 2
	)
	default String codeword()
	{
		return "";
	}
}