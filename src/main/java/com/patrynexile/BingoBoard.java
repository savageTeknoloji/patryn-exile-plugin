package com.patrynexile;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import javax.swing.JComponent;
import javax.swing.JPanel;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.QuantityFormatter;

// A square grid of bingo tiles. Works for any size, such as 3x3, 5x5 or 7x7.
// Tiles your team finished are green, and tiles waiting for approval have an orange edge.
class BingoBoard extends JPanel
{
	private static final int GAP = 2;
	private static final int MAX_SIZE = 10;
	private static final Color DONE = new Color(35, 85, 45);
	private static final Color DONE_HOVER = new Color(45, 105, 57);

	BingoBoard(int boardSize, int width, List<ClanEvent.Task> tasks, Integer myTeamId,
		IntFunction<AsyncBufferedImage> itemIcons, Consumer<ClanEvent.Task> onClick)
	{
		int size = Math.max(1, Math.min(boardSize, MAX_SIZE));
		int tileSize = (width - GAP * (size - 1)) / size;

		setLayout(new GridLayout(size, size, GAP, GAP));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		// position counts from the top left, row by row
		ClanEvent.Task[] byPosition = new ClanEvent.Task[size * size];
		for (ClanEvent.Task task : tasks)
		{
			if (task.getPosition() >= 0 && task.getPosition() < byPosition.length)
			{
				byPosition[task.getPosition()] = task;
			}
		}

		for (ClanEvent.Task task : byPosition)
		{
			add(new Tile(task, tileSize, myTeamId, itemIcons, onClick));
		}
	}

	static String title(ClanEvent.Task task)
	{
		return kindName(task) + ": " + task.getLabel();
	}

	static String status(ClanEvent.Task task, Integer myTeamId)
	{
		String status = points(task.getPoints());
		if (task.isDoneBy(myTeamId))
		{
			return status + " - done";
		}
		boolean waiting = task.isWaitingFor(myTeamId);
		int count = task.countFor(myTeamId);
		// Leave the numbers out once the goal is reached, so the line fits
		if (myTeamId != null && task.getAmount() > 1 && !(waiting && count >= task.getAmount()))
		{
			status += " - " + QuantityFormatter.formatNumber(count) + "/" + QuantityFormatter.formatNumber(task.getAmount());
		}
		return waiting ? status + " - waiting for approval" : status;
	}

	static String points(int points)
	{
		return points == 1 ? "1 point" : points + " points";
	}

	private static String kindName(ClanEvent.Task task)
	{
		switch (String.valueOf(task.getKind()))
		{
			case "drop":
				return "Drop";
			case "kc":
				return "KC";
			case "xp":
				return "XP";
			default:
				return "Task";
		}
	}

	private static class Tile extends JComponent
	{
		private final AsyncBufferedImage icon;
		private final String text;
		private final boolean done;
		private final boolean waiting;
		private boolean hovered;

		Tile(ClanEvent.Task task, int size, Integer myTeamId, IntFunction<AsyncBufferedImage> itemIcons, Consumer<ClanEvent.Task> onClick)
		{
			setPreferredSize(new Dimension(size, size));
			if (task == null)
			{
				icon = null;
				text = "";
				done = false;
				waiting = false;
				return;
			}

			done = task.isDoneBy(myTeamId);
			waiting = task.isWaitingFor(myTeamId);

			boolean hasItem = task.getItemIds() != null && !task.getItemIds().isEmpty();
			icon = hasItem ? itemIcons.apply(task.getItemIds().get(0)) : null;
			boolean showCount = myTeamId != null && ("kc".equals(task.getKind()) || task.isXp()) && task.getAmount() > 1;
			// XP numbers are too long for a tile, so show a percentage
			String count = task.isXp()
				? task.countFor(myTeamId) * 100L / task.getAmount() + "%"
				: task.countFor(myTeamId) + "/" + task.getAmount();
			boolean fits = getFontMetrics(FontManager.getRunescapeSmallFont()).stringWidth(count) <= size - 4;
			text = showCount && fits ? count : kindName(task);
			if (icon != null)
			{
				icon.onLoaded(this::repaint); // item pictures arrive a moment later
			}

			setToolTipText(title(task) + " (" + status(task, myTeamId) + ")");
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			addMouseListener(new MouseAdapter()
			{
				@Override
				public void mouseEntered(MouseEvent e)
				{
					hovered = true;
					repaint();
				}

				@Override
				public void mouseExited(MouseEvent e)
				{
					hovered = false;
					repaint();
				}

				@Override
				public void mousePressed(MouseEvent e)
				{
					onClick.accept(task);
				}
			});
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			if (done)
			{
				g.setColor(hovered ? DONE_HOVER : DONE);
			}
			else
			{
				g.setColor(hovered ? ColorScheme.DARKER_GRAY_HOVER_COLOR : ColorScheme.DARKER_GRAY_COLOR);
			}
			g.fillRect(0, 0, getWidth(), getHeight());

			if (waiting)
			{
				g.setColor(ColorScheme.BRAND_ORANGE);
				g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
			}

			if (icon != null)
			{
				// Shrink the picture on crowded boards, but never enlarge it
				double scale = Math.min(1, Math.min(
					(getWidth() - 2.0) / icon.getWidth(), (getHeight() - 2.0) / icon.getHeight()));
				int w = (int) (icon.getWidth() * scale);
				int h = (int) (icon.getHeight() * scale);
				((Graphics2D) g).setRenderingHint(
					RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g.drawImage(icon, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
				return;
			}

			g.setFont(FontManager.getRunescapeSmallFont());
			g.setColor(ColorScheme.LIGHT_GRAY_COLOR);
			FontMetrics metrics = g.getFontMetrics();
			g.drawString(text, (getWidth() - metrics.stringWidth(text)) / 2,
				(getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
		}
	}
}
