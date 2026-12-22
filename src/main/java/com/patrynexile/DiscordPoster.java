package com.patrynexile;

import com.google.gson.JsonObject;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.ui.DrawManager;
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

	private final DrawManager drawManager;
	private final ScheduledExecutorService executor;
	private final OkHttpClient httpClient;

	@Inject
	private DiscordPoster(DrawManager drawManager, ScheduledExecutorService executor, OkHttpClient httpClient)
	{
		this.drawManager = drawManager;
		this.executor = executor;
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

		// RuneLite hands over the next finished frame, overlays included.
		// Turning it into a file is slow, so that happens on a background thread.
		drawManager.requestNextFrameListener(frame -> executor.submit(() ->
		{
			try
			{
				upload(url, message, toJpeg(frame), onResult);
			}
			catch (IOException | RuntimeException e)
			{
				log.debug("Could not prepare the screenshot", e);
				onResult.accept(false);
			}
		}));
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

	// JPEG keeps big screens well under Discord's upload limit
	private static byte[] toJpeg(Image frame) throws IOException
	{
		BufferedImage copy = new BufferedImage(frame.getWidth(null), frame.getHeight(null), BufferedImage.TYPE_INT_RGB);
		Graphics2D graphics = copy.createGraphics();
		graphics.drawImage(frame, 0, 0, null);
		graphics.dispose();

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		if (!ImageIO.write(copy, "jpg", out))
		{
			throw new IOException("No JPEG writer available");
		}
		return out.toByteArray();
	}
}
