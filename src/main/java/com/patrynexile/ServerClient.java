package com.patrynexile;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import javax.inject.Inject;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

// Asks the clan server what is running. Every call happens in the background.
@Slf4j
class ServerClient
{
	private static final MediaType JSON = MediaType.parse("application/json");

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
	// rsn is used to find your team; it is null when you aren't logged in.
	void fetchEvents(String serverUrl, String rsn, Consumer<List<ClanEvent>> onResult)
	{
		HttpUrl server = parseServer(serverUrl);
		if (server == null)
		{
			log.debug("Server address is not valid");
			onResult.accept(null);
			return;
		}

		get(address(server, "api/events/current"), EventsReply.class, reply ->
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
			get(address(server, "api/events/" + bingo.getId() + "/tasks"), TasksReply.class, tasksReply ->
			{
				if (tasksReply == null || tasksReply.tasks == null)
				{
					onResult.accept(null);
					return;
				}
				bingo.setTasks(tasksReply.tasks);
				if (rsn == null)
				{
					onResult.accept(reply.events);
					return;
				}
				fetchMyTeams(server, rsn, reply.events, onResult);
			});
		});
	}

	private void fetchMyTeams(HttpUrl server, String rsn, List<ClanEvent> events, Consumer<List<ClanEvent>> onResult)
	{
		HttpUrl url = address(server, "api/me").newBuilder().addQueryParameter("rsn", rsn).build();
		get(url, MeReply.class, me ->
		{
			if (me == null || me.teams == null)
			{
				onResult.accept(null);
				return;
			}
			for (ClanEvent event : events)
			{
				me.teams.stream()
					.filter(team -> team.eventId == event.getId())
					.findFirst()
					.ifPresent(team -> event.setMyTeamId(team.teamId));
			}
			onResult.accept(events);
		});
	}

	// onResult gets the server's answer, or null if it is worth trying again later
	void send(String serverUrl, String path, String json, Consumer<SendResult> onResult)
	{
		HttpUrl server = parseServer(serverUrl);
		if (server == null)
		{
			onResult.accept(null);
			return;
		}

		Request request = new Request.Builder()
			.url(address(server, path))
			.post(RequestBody.create(JSON, json))
			.build();
		httpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Could not send to the server", e);
				onResult.accept(null);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				SendResult result = null;
				try (Response r = response)
				{
					log.debug("Server answered {} with code {}", path, r.code());
					if (r.code() < 500)
					{
						result = gson.fromJson(r.body().charStream(), SendResult.class);
					}
				}
				catch (RuntimeException e)
				{
					log.debug("Could not read the server's answer", e);
				}
				onResult.accept(result);
			}
		});
	}

	private static HttpUrl address(HttpUrl server, String path)
	{
		return server.newBuilder().addPathSegments(path).build();
	}

	private <T> void get(HttpUrl url, Class<T> type, Consumer<T> onReply)
	{
		Request request = new Request.Builder().url(url).build();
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

	private static class MeReply
	{
		private List<MyTeam> teams;
	}

	private static class MyTeam
	{
		private int eventId;
		private int teamId;
	}

	// Either a status (pending, approved, rejected, not_needed, counted, screenshot_needed)
	// or the reason it was refused
	@Data
	static class SendResult
	{
		private String status;
		private String error;
		private int have; // kills so far, for counted
		private int need;
	}
}
