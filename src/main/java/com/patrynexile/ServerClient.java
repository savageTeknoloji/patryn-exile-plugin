package com.patrynexile;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

// Asks the clan server what is running. Every call happens in the background.
@Slf4j
class ServerClient
{
	private final OkHttpClient httpClient;
	private final Gson gson;

	@Inject
	ServerClient(OkHttpClient httpClient, Gson gson)
	{
		this.httpClient = httpClient;
		this.gson = gson;
	}

	// onResult gets the running events, or null if the server couldn't be reached.
	// It is not called on the game's thread or the panel's thread.
	void fetchEvents(String serverUrl, Consumer<List<ClanEvent>> onResult)
	{
		HttpUrl server = parseServer(serverUrl);
		if (server == null)
		{
			log.debug("Server address is not valid");
			onResult.accept(null);
			return;
		}

		get(server, "api/events/current", EventsReply.class, reply ->
		{
			if (reply == null || reply.events == null)
			{
				onResult.accept(null);
				return;
			}

			ClanEvent bingo = reply.events.stream().filter(ClanEvent::isBingo).findFirst().orElse(null);
			if (bingo == null)
			{
				onResult.accept(reply.events);
				return;
			}

			// The board needs its tiles, which come from a second request
			get(server, "api/events/" + bingo.getId() + "/tasks", TasksReply.class, tasksReply ->
			{
				if (tasksReply == null || tasksReply.tasks == null)
				{
					onResult.accept(null);
					return;
				}
				bingo.setTasks(tasksReply.tasks);
				onResult.accept(reply.events);
			});
		});
	}

	private <T> void get(HttpUrl server, String path, Class<T> type, Consumer<T> onReply)
	{
		Request request = new Request.Builder().url(server.newBuilder().addPathSegments(path).build()).build();
		httpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Could not reach the server", e);
				onReply.accept(null);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				T reply = null;
				try (Response r = response)
				{
					if (r.isSuccessful())
					{
						reply = gson.fromJson(r.body().charStream(), type);
					}
					else
					{
						log.debug("Server answered with code {}", r.code());
					}
				}
				catch (RuntimeException e)
				{
					log.debug("Could not read the server's answer", e);
				}
				onReply.accept(reply);
			}
		});
	}

	// Plain http is only allowed for a server on this PC; anywhere else must use https
	private static HttpUrl parseServer(String text)
	{
		HttpUrl url = HttpUrl.parse(text.trim());
		if (url == null)
		{
			return null;
		}
		boolean thisPc = url.host().equals("127.0.0.1") || url.host().equals("localhost");
		return url.isHttps() || thisPc ? url : null;
	}

	private static class EventsReply
	{
		private List<ClanEvent> events;
	}

	private static class TasksReply
	{
		private List<ClanEvent.Task> tasks;
	}
}
