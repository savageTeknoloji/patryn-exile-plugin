package com.patrynexile;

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

// Takes a picture of the game, overlays included
@Slf4j
class ScreenshotTaker
{
	private final DrawManager drawManager;
	private final ScheduledExecutorService executor;

	@Inject
	private ScreenshotTaker(DrawManager drawManager, ScheduledExecutorService executor)
	{
		this.drawManager = drawManager;
		this.executor = executor;
	}

	// onTaken gets a JPEG file, or null if it failed. It is called on a background thread.
	void take(Consumer<byte[]> onTaken)
	{
		// RuneLite hands over the next finished frame.
		// Turning it into a file is slow, so that happens on a background thread.
		drawManager.requestNextFrameListener(frame -> executor.submit(() ->
		{
			byte[] jpeg = null;
			try
			{
				jpeg = toJpeg(frame);
			}
			catch (IOException | RuntimeException e)
			{
				log.debug("Could not prepare the screenshot", e);
			}
			onTaken.accept(jpeg);
		}));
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
