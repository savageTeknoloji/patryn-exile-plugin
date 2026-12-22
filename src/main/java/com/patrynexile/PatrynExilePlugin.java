package com.patrynexile;

import com.google.inject.Provides;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.util.Text;
import net.runelite.client.ui.overlay.OverlayManager;
import java.awt.image.BufferedImage;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;

@Slf4j
@PluginDescriptor(
		name = "Patryn Exile"
)
public class PatrynExilePlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private PatrynExileConfig config;

	@Inject
	private ItemManager itemManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private ClientToolbar clientToolbar;

	private NavigationButton navButton;

	@Inject
	private CodewordOverlay codewordOverlay;

	@Override
	protected void startUp() throws Exception
	{
		overlayManager.add(codewordOverlay);

		PatrynExilePanel panel = new PatrynExilePanel();
		BufferedImage icon = ImageUtil.loadImageResource(PatrynExilePlugin.class, "PAEX Pixel.png");

		navButton = NavigationButton.builder()
				.tooltip("Patryn Exile")
				.icon(icon)
				.priority(5)
				.panel(panel)
				.build();

		clientToolbar.addNavigation(navButton);
		log.info("Patryn Exile started!");
	}

	@Override
	protected void shutDown() throws Exception
	{
		overlayManager.remove(codewordOverlay);
		clientToolbar.removeNavigation(navButton);
		log.info("Patryn Exile stopped!");
	}

	// Runs whenever the game state changes; we only care about logging in
	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Patryn Exile plugin is running", null);
		}
	}

	// Runs for every chat line; we filter for drop, KC and PB messages
	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (event.getType() != ChatMessageType.GAMEMESSAGE)
		{
			return;
		}

		String msg = Text.removeTags(event.getMessage());
		if (msg.startsWith("Valuable drop:") || msg.contains("kill count is:") || msg.contains("personal best"))
		{
			log.info("[CHAT] {}", msg);
		}
	}

	// Runs when the Loot Tracker plugin records loot (NPC drops, chests, clues)
	@Subscribe
	public void onLootReceived(LootReceived event)
	{
		for (ItemStack item : event.getItems())
		{
			String name = itemManager.getItemComposition(item.getId()).getName();
			log.info("[LOOT] {} x{} from {}", name, item.getQuantity(), event.getName());
		}
	}

	@Provides
	PatrynExileConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PatrynExileConfig.class);
	}
}