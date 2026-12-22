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

	@ConfigItem(
			keyName = "postDrops",
			name = "Post drops to Discord",
			description = "Posts a screenshot and your RSN to the webhook below when you get a listed drop",
			warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers",
			position = 3
	)
	default boolean postDrops()
	{
		return false;
	}

	@ConfigItem(
			keyName = "webhookUrl",
			name = "Discord webhook URL",
			description = "Keep this private: anyone who has it can post to your channel",
			secret = true,
			position = 4
	)
	default String webhookUrl()
	{
		return "";
	}

	@ConfigItem(
			keyName = "dropItems",
			name = "Drops to post",
			description = "Exact item names separated by commas, for example: Bones, Cowhide",
			position = 5
	)
	default String dropItems()
	{
		return "";
	}

	@ConfigItem(
			keyName = "connectServer",
			name = "Connect to clan server",
			description = "Shows live clan events in the side panel. Your RSN is sent so the server can find your team",
			warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers",
			position = 6
	)
	default boolean connectServer()
	{
		return false;
	}

	@ConfigItem(
			keyName = "serverUrl",
			name = "Server address",
			description = "Where the clan server is. The default is a server running on this PC",
			position = 7
	)
	default String serverUrl()
	{
		return "http://127.0.0.1:3000";
	}

	@ConfigItem(
			keyName = "sendDrops",
			name = "Send bingo progress",
			description = "Sends your RSN, boss KC and screenshots to the clan server for tiles your team needs",
			warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers",
			position = 8
	)
	default boolean sendDrops()
	{
		return false;
	}
}