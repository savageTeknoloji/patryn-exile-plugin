package com.patrynexile;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
	// Such as "Your Giant Mole kill count is: 12." or "Your completed Chambers of Xeric count is: 1,234."
	private static final Pattern KILL_COUNT = Pattern.compile(
		"Your (?:completion count for |subdued |completed )?(?<boss>.+?) "
			+ "(?:(?:kill|harvest|lap|completion|success) )?(?:count )?is: ?(?:@.+?@)?(?<kc>[0-9,]+)");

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

	@Inject
	private ScreenshotTaker screenshotTaker;

	@Inject
	private BingoSender bingoSender;

	// Counts refreshes, so a slow old answer can't replace a newer one
	private final AtomicInteger refreshCount = new AtomicInteger();

	private PatrynExilePanel panel;
	private NavigationButton navButton;

	private volatile String rsn;       // null when not logged in
	private volatile ClanEvent bingo;  // the running bingo from the last refresh, or null

	private boolean statusSet; // footer shows the current RSN and world
	private boolean greeted;   // "plugin is running" already said this login

	@Override
	protected void startUp() throws Exception
	{
		overlayManager.add(codewordOverlay);

		panel = new PatrynExilePanel(itemManager::getImage, this::refreshEvents, this::submitManualTask);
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
		bingoSender.cancelAll();
		bingo = null;
		rsn = null;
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

		serverClient.fetchEvents(config.serverUrl(), rsn, events -> SwingUtilities.invokeLater(() ->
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
				bingo = events.stream().filter(ClanEvent::isBingo).findFirst().orElse(null);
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
			bingoSender.cancelAll();
			SwingUtilities.invokeLater(() ->
			{
				bingo = null;
				panel.showNotConnected();
				refreshEvents();
			});
		}
		else if (event.getKey().equals("sendDrops") && !config.sendDrops())
		{
			bingoSender.cancelAll();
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
			refreshCount.incrementAndGet(); // an answer still on its way is for the old account
			rsn = null;
			bingo = null; // the next account may be on another team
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

		rsn = Text.toJagexName(player.getName());
		refreshEvents(); // now that the server can be asked for your team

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
		// Players who filter their game chat get KC lines as SPAM
		if (event.getType() != ChatMessageType.GAMEMESSAGE && event.getType() != ChatMessageType.SPAM)
		{
			return;
		}

		String msg = Text.removeTags(event.getMessage());
		Matcher killCount = KILL_COUNT.matcher(msg);
		if (killCount.find())
		{
			sendBingoKill(killCount.group("boss"), Integer.parseInt(killCount.group("kc").replace(",", "")));
		}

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

		sendBingoDrops(event);
	}

	private boolean canSendBingo()
	{
		return config.connectServer() && config.sendDrops() && bingo != null && rsn != null;
	}

	private void sendBingoKill(String boss, int killCount)
	{
		ClanEvent current = bingo;
		String player = rsn;
		if (!canSendBingo() || current == null || player == null)
		{
			return;
		}

		for (ClanEvent.Task task : current.getTasks())
		{
			if (task.countsKillsOf(boss) && task.isNeededBy(current.getMyTeamId()))
			{
				bingoSender.sendKill(config.serverUrl(), player, task, killCount, this::onBingoNews,
					() -> sendBingoScreenshot(player, task, null, 1, null));
			}
		}
	}

	// Called by the panel's Submit screenshot button. Returns what to show under the tile.
	private String submitManualTask(ClanEvent.Task task)
	{
		String player = rsn;
		if (player == null)
		{
			return "Log in first";
		}
		if (!canSendBingo())
		{
			return "Turn on Send bingo progress";
		}
		if (bingoSender.isSending(task.getId()))
		{
			return "Already sending";
		}
		sendBingoScreenshot(player, task, null, 1, null);
		return "Sending a screenshot...";
	}

	private void sendBingoDrops(LootReceived event)
	{
		ClanEvent current = bingo;
		String player = rsn;
		if (!canSendBingo() || current == null || player == null)
		{
			return;
		}

		for (ClanEvent.Task task : current.getTasks())
		{
			if (!task.isNeededBy(current.getMyTeamId()) || bingoSender.isSending(task.getId()))
			{
				continue;
			}

			int itemId = -1;
			int quantity = 0;
			for (ItemStack item : event.getItems())
			{
				int id = itemManager.canonicalize(item.getId()); // noted items count as the real item
				if (task.accepts(id))
				{
					itemId = id;
					quantity += item.getQuantity();
				}
			}

			if (quantity > 0)
			{
				sendBingoScreenshot(player, task, itemId, quantity, event.getName());
			}
		}
	}

	// itemId and source are null for anything that isn't a drop
	private void sendBingoScreenshot(String player, ClanEvent.Task task, Integer itemId, int quantity, String source)
	{
		String serverUrl = config.serverUrl();
		screenshotTaker.take(screenshot ->
		{
			if (!config.sendDrops())
			{
				return; // turned off in the meantime
			}
			if (screenshot == null)
			{
				say("Bingo: couldn't take a screenshot of " + task.getLabel() + ". Take your own.");
				return;
			}

			bingoSender.sendScreenshot(serverUrl, player, task, itemId, quantity, source, screenshot, this::onBingoNews);
		});
	}

	private void onBingoNews(String news)
	{
		say(news);
		refreshEvents(); // so the board shows the change
	}

	// Safe to call from any thread
	private void say(String message)
	{
		// Some of the text comes from the server, so make sure it can't contain formatting
		String safe = Text.escapeJagex(message);
		clientThread.invoke(() ->
		{
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", safe, null);
		});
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
			say(sent
				? "Posted to Discord: " + items
				: "Couldn't post to Discord. Check the webhook URL in the plugin settings.");
		});
	}

	@Provides
	PatrynExileConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PatrynExileConfig.class);
	}
}