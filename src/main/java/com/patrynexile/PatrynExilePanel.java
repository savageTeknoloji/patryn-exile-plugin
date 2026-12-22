package com.patrynexile;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import javax.swing.SwingUtilities;

class PatrynExilePanel extends PluginPanel
{
    private static final String HOME = "Home";
    private static final Color TEAM_A = ColorScheme.BRAND_ORANGE;
    private static final Color TEAM_B = new Color(74, 144, 217);

    // Mock event data until the server exists.
    // Positive = Team A is ahead on that rope, negative = Team B.
    private static final int ROPE_CAP = 10;
    private static final String[] ROPES = {
            "Raids", "God Wars", "Wilderness", "Slayer", "DT2 bosses",
            "Zulrah & Vorkath", "Skilling", "Clues", "Minigames"
    };
    private static final int[] POSITIONS = {3, -2, 6, 10, -5, 1, -10, 4, -1};

    private final CardLayout cards = new CardLayout();
    private final JPanel pages = new JPanel(cards);
    private final JLabel footer = makeLabel("Not logged in", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR);

    PatrynExilePanel()
    {
        setLayout(new BorderLayout(0, 8));

        pages.setBackground(ColorScheme.DARK_GRAY_COLOR);
        pages.add(buildHome(), HOME);
        pages.add(buildTugOfWarPage(), "Tug of War");
        for (String name : new String[]{"Events", "Bingo", "Drops", "PBs", "Leaderboard", "Profile"})
        {
            pages.add(buildComingSoonPage(name), name);
        }

        add(buildHeader(), BorderLayout.NORTH);
        add(pages, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);
    }

    private void showPage(String name)
    {
        cards.show(pages, name);
    }

    // ---------- Shared pieces ----------

    private JPanel buildHeader()
    {
        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBackground(ColorScheme.DARK_GRAY_COLOR);
        header.add(makeLabel("Patryn Exile", FontManager.getRunescapeBoldFont(), ColorScheme.BRAND_ORANGE));
        header.add(makeLabel("Clan hub", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR));
        return header;
    }

    // Safe to call from any thread: the change is handed to Swing's thread
    void setStatus(String text)
    {
        SwingUtilities.invokeLater(() -> footer.setText(text));
    }

    private JPanel buildPageHeader(String title)
    {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(ColorScheme.DARK_GRAY_COLOR);

        JLabel back = makeLabel("< Back", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR);
        back.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        back.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                showPage(HOME);
            }
        });

        bar.add(back, BorderLayout.WEST);
        bar.add(makeLabel(title, FontManager.getRunescapeBoldFont(), Color.WHITE), BorderLayout.EAST);
        return bar;
    }

    private static JLabel makeLabel(String text, Font font, Color color)
    {
        JLabel label = new JLabel(text);
        label.setFont(font);
        label.setForeground(color);
        return label;
    }

    // Keeps a page pinned to the top so it doesn't stretch to the tallest page's height
    private static JPanel topAligned(JPanel content)
    {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(ColorScheme.DARK_GRAY_COLOR);
        wrapper.add(content, BorderLayout.NORTH);
        return wrapper;
    }

    // ---------- Home page ----------

    private JPanel buildHome()
    {
        JPanel home = new JPanel(new BorderLayout(0, 6));
        home.setBackground(ColorScheme.DARK_GRAY_COLOR);

        home.add(makeTile("Tug of War", "Live - Team A leads 5-4", ColorScheme.BRAND_ORANGE), BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(0, 2, 6, 6));
        grid.setBackground(ColorScheme.DARK_GRAY_COLOR);
        grid.add(makeTile("Events", "1 upcoming", null));
        grid.add(makeTile("Bingo", "None running", null));
        grid.add(makeTile("Drops", "Latest: Tbow", null));
        grid.add(makeTile("PBs", "Record: ToA 3p", null));
        grid.add(makeTile("Leaderboard", "You're #12", null));
        grid.add(makeTile("Profile", "Not linked", null));
        home.add(grid, BorderLayout.CENTER);

        return topAligned(home);
    }

    private JPanel makeTile(String name, String status, Color statusColor)
    {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        panel.setBorder(new EmptyBorder(8, 8, 8, 8));
        panel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        panel.add(makeLabel(name, FontManager.getRunescapeBoldFont(), Color.WHITE));
        panel.add(makeLabel(status, FontManager.getRunescapeSmallFont(),
                statusColor != null ? statusColor : ColorScheme.LIGHT_GRAY_COLOR));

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
                panel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
                showPage(name);
            }
        });

        return panel;
    }

    // ---------- Tug of War page ----------

    private JPanel buildTugOfWarPage()
    {
        JPanel page = new JPanel(new DynamicGridLayout(0, 1, 0, 6));
        page.setBackground(ColorScheme.DARK_GRAY_COLOR);
        page.add(buildPageHeader("Tug of War"));

        // Count ropes each team is ahead on
        int teamA = 0;
        int teamB = 0;
        for (int p : POSITIONS)
        {
            if (p > 0)
            {
                teamA++;
            }
            else if (p < 0)
            {
                teamB++;
            }
        }

        JPanel score = new JPanel(new BorderLayout());
        score.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        score.setBorder(new EmptyBorder(6, 8, 6, 8));
        score.add(makeLabel("Team A  " + teamA, FontManager.getRunescapeBoldFont(), TEAM_A), BorderLayout.WEST);
        score.add(makeLabel(teamB + "  Team B", FontManager.getRunescapeBoldFont(), TEAM_B), BorderLayout.EAST);
        page.add(score);

        for (int i = 0; i < ROPES.length; i++)
        {
            page.add(buildRopeRow(ROPES[i], POSITIONS[i]));
        }

        page.add(makeLabel("Mock data until the server is live", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR));
        return topAligned(page);
    }

    private JPanel buildRopeRow(String name, int position)
    {
        String status;
        Color statusColor;
        if (position >= ROPE_CAP)
        {
            status = "Won - Team A";
            statusColor = TEAM_A;
        }
        else if (position <= -ROPE_CAP)
        {
            status = "Won - Team B";
            statusColor = TEAM_B;
        }
        else if (position > 0)
        {
            status = "Team A +" + position;
            statusColor = TEAM_A;
        }
        else if (position < 0)
        {
            status = "Team B +" + (-position);
            statusColor = TEAM_B;
        }
        else
        {
            status = "Even";
            statusColor = ColorScheme.LIGHT_GRAY_COLOR;
        }

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(makeLabel(name, FontManager.getRunescapeSmallFont(), Color.WHITE), BorderLayout.WEST);
        top.add(makeLabel(status, FontManager.getRunescapeSmallFont(), statusColor), BorderLayout.EAST);

        JPanel row = new JPanel(new BorderLayout(0, 3));
        row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        row.setBorder(new EmptyBorder(5, 8, 6, 8));
        row.add(top, BorderLayout.NORTH);
        row.add(new RopeBar(position, ROPE_CAP), BorderLayout.CENTER);
        return row;
    }

    // ---------- Placeholder pages ----------

    private JPanel buildComingSoonPage(String name)
    {
        JPanel page = new JPanel(new DynamicGridLayout(0, 1, 0, 6));
        page.setBackground(ColorScheme.DARK_GRAY_COLOR);
        page.add(buildPageHeader(name));
        page.add(makeLabel("Coming soon", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR));
        return topAligned(page);
    }

    // ---------- The rope bar: a tiny component that paints itself ----------

    private static class RopeBar extends JComponent
    {
        private final int position;
        private final int cap;

        RopeBar(int position, int cap)
        {
            this.position = position;
            this.cap = cap;
            setPreferredSize(new Dimension(0, 8));
        }

        @Override
        protected void paintComponent(Graphics g)
        {
            int w = getWidth();
            int h = getHeight();
            int mid = w / 2;

            // Track
            g.setColor(ColorScheme.MEDIUM_GRAY_COLOR);
            g.fillRect(0, 0, w, h);

            // Fill from the centre toward the team that's pulling
            int fill = (int) Math.round((double) Math.min(Math.abs(position), cap) / cap * mid);
            if (position > 0)
            {
                g.setColor(TEAM_A);
                g.fillRect(mid - fill, 0, fill, h);
            }
            else if (position < 0)
            {
                g.setColor(TEAM_B);
                g.fillRect(mid, 0, fill, h);
            }

            // Centre marker
            g.setColor(Color.WHITE);
            g.fillRect(mid - 1, 0, 2, h);
        }
    }
}