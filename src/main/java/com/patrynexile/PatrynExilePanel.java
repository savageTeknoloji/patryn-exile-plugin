package com.patrynexile;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

@Slf4j
class PatrynExilePanel extends PluginPanel
{
    PatrynExilePanel()
    {
        setLayout(new BorderLayout(0, 8));
        add(buildHeader(), BorderLayout.NORTH);
        add(buildTiles(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);
    }

    private JPanel buildHeader()
    {
        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBackground(ColorScheme.DARK_GRAY_COLOR);

        JLabel title = new JLabel("Patryn Exile");
        title.setFont(FontManager.getRunescapeBoldFont());
        title.setForeground(ColorScheme.BRAND_ORANGE);

        JLabel subtitle = new JLabel("Clan hub");
        subtitle.setFont(FontManager.getRunescapeSmallFont());
        subtitle.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

        header.add(title);
        header.add(subtitle);
        return header;
    }

    private JPanel buildTiles()
    {
        JPanel wrapper = new JPanel(new BorderLayout(0, 6));
        wrapper.setBackground(ColorScheme.DARK_GRAY_COLOR);

        // Wide tile for the live event (mock data for now)
        wrapper.add(makeTile("Tug of War", "Live - Team A leads 5-4", ColorScheme.BRAND_ORANGE), BorderLayout.NORTH);

        // Two-column grid of page tiles
        JPanel grid = new JPanel(new GridLayout(0, 2, 6, 6));
        grid.setBackground(ColorScheme.DARK_GRAY_COLOR);
        grid.add(makeTile("Events", "1 upcoming", null));
        grid.add(makeTile("Bingo", "None running", null));
        grid.add(makeTile("Drops", "Latest: Tbow", null));
        grid.add(makeTile("PBs", "Record: ToA 3p", null));
        grid.add(makeTile("Leaderboard", "You're #12", null));
        grid.add(makeTile("Profile", "Not linked", null));

        wrapper.add(grid, BorderLayout.CENTER);
        return wrapper;
    }

    private JPanel makeTile(String name, String status, Color statusColor)
    {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        panel.setBorder(new EmptyBorder(8, 8, 8, 8));

        JLabel nameLabel = new JLabel(name);
        nameLabel.setFont(FontManager.getRunescapeBoldFont());
        nameLabel.setForeground(Color.WHITE);

        JLabel statusLabel = new JLabel(status);
        statusLabel.setFont(FontManager.getRunescapeSmallFont());
        statusLabel.setForeground(statusColor != null ? statusColor : ColorScheme.LIGHT_GRAY_COLOR);

        panel.add(nameLabel);
        panel.add(statusLabel);

        // Hover highlight and click handling
        panel.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseEntered(MouseEvent e)
            {
                panel.setBackground(ColorScheme.DARKER_GRAY_HOVER_COLOR);
            }

            @Override
            public void mouseExited(MouseEvent e)
            {
                panel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
            }

            @Override
            public void mouseClicked(MouseEvent e)
            {
                log.info("Tile clicked: {}", name);
            }
        });

        return panel;
    }

    private JLabel buildFooter()
    {
        JLabel footer = new JLabel("Offline - mock data");
        footer.setFont(FontManager.getRunescapeSmallFont());
        footer.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        return footer;
    }
}