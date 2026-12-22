package com.patrynexile;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.task.Schedule;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;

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
	private CodewordOverlay codewordOverlay;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ClientThread clientThread;

	@Inject
	private DiscordPoster discordPoster;

	@Inject
	private ServerClient serverClient;

	// Counts refreshes, so a slow old answer can't replace a newer one
	private final AtomicInteger refreshCount = new AtomicInteger();

	private PatrynExilePanel panel;
	private NavigationButton navButton;

	private boolean statusSet; // footer shows the current RSN and world
	private boolean greeted;   // "plugin is running" already said this login

	@Override
	protected void startUp() throws Exception
	{
		overlayManager.add(codewordOverlay);

		panel = new PatrynExilePanel(itemManager::getImage, this::refreshEvents);
		BufferedImage icon = ImageUtil.loadImageResource(PatrynExilePlugin.class, "PAEX Pixel.png");

		navButton = NavigationButton.builder()
				.tooltip("Patryn Exile")
				.icon(icon)
				.priority(5)
				.panel(panel)
				.build();

		clientToolbar.addNavigation(navButton);
		refreshEvents();
		log.info("Patryn Exile started!");
	}

	@Override
	protected void shutDown() throws Exception
	{
		overlayManager.remove(codewordOverlay);
		clientToolbar.removeNavigation(navButton);
		refreshCount.incrementAndGet(); // ignore any answer still on its way
		statusSet = false;
		greeted = false;
		log.info("Patryn Exile stopped!");
	}

	// Also runs when the plugin starts, the panel opens or the server settings change
	@Schedule(period = 60, unit = ChronoUnit.SECONDS, asynchronous = true)
	public void refreshEvents()
	{
		int refresh = refreshCount.incrementAndGet();
		if (!config.connectServer())
		{
			return;
		}

		serverClient.fetchEvents(config.serverUrl(), events -> SwingUtilities.invokeLater(() ->
		{
			if (refresh != refreshCount.get())
			{
				return;
			}

			if (events == null)
			{
				panel.showServerOffline();
			}
			else
			{
				panel.showEvents(events);
			}
		}));
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!event.getGroup().equals("patrynexile"))
		{
			return;
		}

		if (event.getKey().equals("connectServer") || event.getKey().equals("serverUrl"))
		{
			refreshCount.incrementAndGet();
			SwingUtilities.invokeLater(() ->
			{
				panel.showNotConnected();
				refreshEvents();
			});
		}
	}

	// Login screen resets everything; a world hop only resets the footer
	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN)
		{
			statusSet = false;
			greeted = false;
			panel.setStatus("Not logged in");
		}
		else if (state == GameState.HOPPING)
		{
			statusSet = false;
		}
	}

	// Runs every game tick (0.6s). Your player isn't ready the instant you log in,
	// so keep checking until the name is available, then stop.
	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (statusSet)
		{
			return;
		}

		Player player = client.getLocalPlayer();
		if (player == null || player.getName() == null)
		{
			return; // not ready yet, try again next tick
		}

		panel.setStatus(player.getName() + " - World " + client.getWorld());
		statusSet = true;

		if (!greeted)
		{
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Patryn Exile plugin is running", null);
			greeted = true;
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
		List<String> wanted = Text.fromCSV(config.dropItems());
		List<String> matches = new ArrayList<>();

		for (ItemStack item : event.getItems())
		{
			String name = itemManager.getItemComposition(item.getId()).getName();
			log.info("[LOOT] {} x{} from {}", name, item.getQuantity(), event.getName());

			if (wanted.stream().anyMatch(name::equalsIgnoreCase))
			{
				matches.add(name + " x" + item.getQuantity());
			}
		}

		if (config.postDrops() && !matches.isEmpty())
		{
			postDrop(String.join(", ", matches), event.getName());
		}
	}

	// One post per kill, even if several listed items dropped together
	private void postDrop(String items, String source)
	{
		Player player = client.getLocalPlayer();
		if (player == null || player.getName() == null)
		{
			return;
		}

		String message = player.getName() + " received " + items + " from " + source;
		discordPoster.post(config.webhookUrl(), message, sent ->
		{
			String result = sent
				? "Posted to Discord: " + items
				: "Couldn't post to Discord. Check the webhook URL in the plugin settings.";

			// The answer arrives on another thread, so hop back to the game's thread to use chat
			clientThread.invoke(() ->
			{
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", result, null);
			});
		});
	}

	@Provides
	PatrynExileConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PatrynExileConfig.class);
	}
}