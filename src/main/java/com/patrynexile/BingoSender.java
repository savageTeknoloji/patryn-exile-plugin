package com.patrynexile;

import com.google.gson.JsonObject;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.inject.Inject;

// Sends bingo screenshots and kills to the clan server, and keeps trying for a while if it can't be reached.
// onNews gets a line for the chat box each time there is something to tell the player.
class BingoSender
{
	// How long to wait before each new try, about 20 minutes in total
	private static final int[] RETRY_SECONDS = {5, 15, 30, 60, 120, 300, 300, 300};

	// Each waiting screenshot is held in memory, so don't let them pile up
	private static final int MAX_WAITING = 20;

	private final ServerClient serverClient;
	private final ScheduledExecutorService executor;
	private final Map<Integer, Message> screenshots = new HashMap<>(); // by task id
	private final Map<Integer, Message> kills = new HashMap<>(); // by task id

	@Inject
	BingoSender(ServerClient serverClient, ScheduledExecutorService executor)
	{
		this.serverClient = serverClient;
		this.executor = executor;
	}

	// Whether a screenshot for this task is on its way
	synchronized boolean isSending(int taskId)
	{
		return screenshots.containsKey(taskId);
	}

	// itemId and source are null for anything that isn't a drop
	synchronized void sendScreenshot(String serverUrl, String rsn, ClanEvent.Task task, Integer itemId, int quantity,
		String source, byte[] screenshot, Consumer<String> onNews)
	{
		if (screenshots.containsKey(task.getId()))
		{
			return;
		}
		if (screenshots.size() >= MAX_WAITING)
		{
			onNews.accept("Bingo: too many screenshots are waiting, so " + task.getLabel() + " wasn't sent. Take your own.");
			return;
		}

		JsonObject body = new JsonObject();
		body.addProperty("clientId", UUID.randomUUID().toString()); // lets the server spot a repeat
		body.addProperty("rsn", rsn);
		body.addProperty("taskId", task.getId());
		if (itemId != null)
		{
			body.addProperty("itemId", itemId);
			body.addProperty("quantity", quantity);
			body.addProperty("source", source);
		}
		body.addProperty("screenshot", Base64.getEncoder().encodeToString(screenshot));

		start(new Message(screenshots, serverUrl, "api/submissions", task, body, onNews, null));
	}

	// The KC includes every earlier kill, so a newer one replaces one that is still waiting.
	// onGoalReached runs when the server wants a screenshot because the team has enough kills.
	synchronized void sendKill(String serverUrl, String rsn, ClanEvent.Task task, int killCount,
		Consumer<String> onNews, Runnable onGoalReached)
	{
		JsonObject body = new JsonObject();
		body.addProperty("rsn", rsn);
		body.addProperty("taskId", task.getId());
		body.addProperty("killCount", killCount);

		// If earlier kills never arrived, tell the server where they started
		Message older = kills.get(task.getId());
		int firstKillCount = older == null ? killCount : Math.min(older.firstKillCount, killCount);
		body.addProperty("firstKillCount", firstKillCount);

		Message message = new Message(kills, serverUrl, "api/kills", task, body, onNews, onGoalReached);
		message.firstKillCount = firstKillCount;
		if (older != null)
		{
			older.cancelRetry();
			message.warned = older.warned; // don't repeat the same warning on every kill
		}
		start(message);
	}

	// Forgets everything that hasn't been sent yet
	synchronized void cancelAll()
	{
		screenshots.values().forEach(Message::cancelRetry);
		kills.values().forEach(Message::cancelRetry);
		screenshots.clear();
		kills.clear();
	}

	private synchronized void start(Message message)
	{
		message.queue.put(message.taskId, message);
		attempt(message);
	}

	private synchronized void attempt(Message message)
	{
		if (message.isWaiting())
		{
			serverClient.send(message.serverUrl, message.path, message.body, result -> handle(message, result));
		}
	}

	private void handle(Message message, ServerClient.SendResult result)
	{
		String news = null;
		synchronized (this)
		{
			if (!message.isWaiting())
			{
				return; // cancelled or replaced while the server was answering
			}

			if (result == null && message.tries < RETRY_SECONDS.length)
			{
				message.retry = executor.schedule(() -> attempt(message), RETRY_SECONDS[message.tries], TimeUnit.SECONDS);
				message.tries++;
				if (!message.warned)
				{
					message.warned = true;
					news = "Bingo: can't reach the clan server. Still trying to send " + message.label + ".";
				}
			}
			else
			{
				message.queue.remove(message.taskId);
				news = describe(message, result);
			}
		}

		if (news != null)
		{
			message.onNews.accept(news);
		}
		if (result != null && "screenshot_needed".equals(result.getStatus()) && message.onGoalReached != null)
		{
			message.onGoalReached.run();
		}
	}

	// Returns null when there is nothing worth telling the player
	private static String describe(Message message, ServerClient.SendResult result)
	{
		if (result == null)
		{
			return message.onGoalReached == null
				? "Bingo: gave up sending " + message.label + ". Take your own screenshot and tell staff."
				: "Bingo: gave up sending your KC for " + message.label + ". Tell staff if your next kill doesn't catch up.";
		}
		if (result.getError() != null)
		{
			return "Bingo: " + message.label + " wasn't accepted. " + result.getError() + ".";
		}

		switch (String.valueOf(result.getStatus()))
		{
			case "counted":
				return "Bingo: " + message.label + ", " + result.getHave() + " of " + result.getNeed() + " done.";
			case "not_needed": // a teammate already sent it, so stay quiet on every kill
			case "screenshot_needed": // the screenshot gets its own message
				return null;
			default:
				return "Bingo: " + message.label + " sent for approval.";
		}
	}

	private static class Message
	{
		private final Map<Integer, Message> queue;
		private final String serverUrl;
		private final String path;
		private final int taskId;
		private final String label;
		private final String body;
		private final Consumer<String> onNews;
		private final Runnable onGoalReached; // only for kills
		private int firstKillCount; // only for kills
		private int tries;
		private boolean warned;
		private ScheduledFuture<?> retry;

		private Message(Map<Integer, Message> queue, String serverUrl, String path, ClanEvent.Task task,
			JsonObject body, Consumer<String> onNews, Runnable onGoalReached)
		{
			this.queue = queue;
			this.serverUrl = serverUrl;
			this.path = path;
			this.taskId = task.getId();
			this.label = task.getLabel();
			this.body = body.toString();
			this.onNews = onNews;
			this.onGoalReached = onGoalReached;
		}

		private boolean isWaiting()
		{
			return queue.get(taskId) == this;
		}

		private void cancelRetry()
		{
			if (retry != null)
			{
				retry.cancel(false);
			}
		}
	}
}
