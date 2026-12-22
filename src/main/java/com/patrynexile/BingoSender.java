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

// Sends bingo drops to the clan server, and keeps trying for a while if it can't be reached
class BingoSender
{
	// How long to wait before each new try, about 20 minutes in total
	private static final int[] RETRY_SECONDS = {5, 15, 30, 60, 120, 300, 300, 300};

	// Each waiting drop holds a screenshot in memory, so don't let them pile up
	private static final int MAX_WAITING = 20;

	private final ServerClient serverClient;
	private final ScheduledExecutorService executor;
	private final Map<Integer, Drop> waiting = new HashMap<>(); // by task id

	@Inject
	BingoSender(ServerClient serverClient, ScheduledExecutorService executor)
	{
		this.serverClient = serverClient;
		this.executor = executor;
	}

	synchronized boolean isSending(int taskId)
	{
		return waiting.containsKey(taskId);
	}

	// onNews gets a line for the chat box each time there is something to tell the player
	synchronized void send(String serverUrl, String rsn, ClanEvent.Task task, int itemId, int quantity,
		String source, byte[] screenshot, Consumer<String> onNews)
	{
		if (waiting.containsKey(task.getId()))
		{
			return;
		}
		if (waiting.size() >= MAX_WAITING)
		{
			onNews.accept("Bingo: too many drops are waiting, so " + task.getLabel() + " wasn't sent. Take your own screenshot.");
			return;
		}

		JsonObject body = new JsonObject();
		body.addProperty("clientId", UUID.randomUUID().toString()); // lets the server spot a repeat
		body.addProperty("rsn", rsn);
		body.addProperty("taskId", task.getId());
		body.addProperty("itemId", itemId);
		body.addProperty("quantity", quantity);
		body.addProperty("source", source);
		body.addProperty("screenshot", Base64.getEncoder().encodeToString(screenshot));

		Drop drop = new Drop(serverUrl, task.getId(), task.getLabel(), body.toString(), onNews);
		waiting.put(drop.taskId, drop);
		attempt(drop);
	}

	// Forgets every drop that hasn't been sent yet
	synchronized void cancelAll()
	{
		for (Drop drop : waiting.values())
		{
			if (drop.retry != null)
			{
				drop.retry.cancel(false);
			}
		}
		waiting.clear();
	}

	private synchronized void attempt(Drop drop)
	{
		if (waiting.get(drop.taskId) == drop) // not cancelled
		{
			serverClient.sendDrop(drop.serverUrl, drop.body, result -> handle(drop, result));
		}
	}

	private void handle(Drop drop, ServerClient.DropResult result)
	{
		String news;
		synchronized (this)
		{
			if (waiting.get(drop.taskId) != drop)
			{
				return; // cancelled while the server was answering
			}

			if (result == null && drop.tries < RETRY_SECONDS.length)
			{
				drop.retry = executor.schedule(() -> attempt(drop), RETRY_SECONDS[drop.tries], TimeUnit.SECONDS);
				drop.tries++;
				news = drop.tries == 1 ? "Bingo: can't reach the clan server. Still trying to send " + drop.label + "." : null;
			}
			else
			{
				waiting.remove(drop.taskId);
				news = describe(drop, result);
			}
		}

		if (news != null)
		{
			drop.onNews.accept(news);
		}
	}

	private static String describe(Drop drop, ServerClient.DropResult result)
	{
		if (result == null)
		{
			return "Bingo: gave up sending " + drop.label + ". Take your own screenshot and tell staff.";
		}
		if (result.getError() != null)
		{
			return "Bingo: " + drop.label + " wasn't accepted. " + result.getError() + ".";
		}
		// not_needed means a teammate already sent it, which isn't worth a message on every kill
		return "not_needed".equals(result.getStatus()) ? null : "Bingo: " + drop.label + " sent for approval.";
	}

	private static class Drop
	{
		private final String serverUrl;
		private final int taskId;
		private final String label;
		private final String body;
		private final Consumer<String> onNews;
		private int tries;
		private ScheduledFuture<?> retry;

		private Drop(String serverUrl, int taskId, String label, String body, Consumer<String> onNews)
		{
			this.serverUrl = serverUrl;
			this.taskId = taskId;
			this.label = label;
			this.body = body;
			this.onNews = onNews;
		}
	}
}
