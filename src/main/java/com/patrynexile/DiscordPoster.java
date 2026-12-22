package com.patrynexile;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.function.Consumer;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

// Takes a screenshot of the game and posts it, with a message, to a Discord webhook
@Slf4j
class DiscordPoster
{
	private static final MediaType JPEG = MediaType.parse("image/jpeg");

	private final ScreenshotTaker screenshotTaker;
	private final OkHttpClient httpClient;

	@Inject
	private DiscordPoster(ScreenshotTaker screenshotTaker, OkHttpClient httpClient)
	{
		this.screenshotTaker = screenshotTaker;
		this.httpClient = httpClient;
	}

	// onResult gets true if Discord accepted the post. It is not called on the game's thread.
	void post(String webhookUrl, String message, Consumer<Boolean> onResult)
	{
		HttpUrl url = parseWebhook(webhookUrl);
		if (url == null)
		{
			log.debug("Webhook URL is missing or is not a Discord webhook");
			onResult.accept(false);
			return;
		}

		screenshotTaker.take(screenshot ->
		{
			if (screenshot == null)
			{
				onResult.accept(false);
				return;
			}
			upload(url, message, screenshot, onResult);
		});
	}

	private void upload(HttpUrl url, String message, byte[] screenshot, Consumer<Boolean> onResult)
	{
		JsonObject payload = new JsonObject();
		payload.addProperty("content", message);

		RequestBody body = new MultipartBody.Builder()
			.setType(MultipartBody.FORM)
			.addFormDataPart("payload_json", payload.toString())
			.addFormDataPart("file", "drop.jpg", RequestBody.create(JPEG, screenshot))
			.build();

		Request request = new Request.Builder().url(url).post(body).build();

		// enqueue sends it in the background, so the game never waits for Discord
		httpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Could not reach Discord", e);
				onResult.accept(false);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (Response r = response)
				{
					log.debug("Discord answered with code {}", r.code());
					onResult.accept(r.isSuccessful());
				}
			}
		});
	}

	// Only accept real Discord webhook addresses, so a wrong paste can't send screenshots elsewhere
	private static HttpUrl parseWebhook(String text)
	{
		HttpUrl url = HttpUrl.parse(text.trim());
		if (url == null || !url.isHttps() || !url.encodedPath().startsWith("/api/webhooks/"))
		{
			return null;
		}

		String host = url.host();
		boolean discord = host.equals("discord.com") || host.endsWith(".discord.com") || host.equals("discordapp.com");
		return discord ? url : null;
	}
}
