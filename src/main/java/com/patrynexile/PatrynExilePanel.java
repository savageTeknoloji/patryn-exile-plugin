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
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntFunction;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.AsyncBufferedImage;
import javax.swing.SwingUtilities;

class PatrynExilePanel extends PluginPanel
{
    private static final String HOME = "Home";
    private static final Color TEAM_A = ColorScheme.BRAND_ORANGE;
    private static final Color TEAM_B = new Color(74, 144, 217);

    private static final DateTimeFormatter END_TIME = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a");

    // Mock Tug of War data until its rules are set.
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
    private final JLabel connection = makeLabel("", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR);

    // Filled in from the server
    private final JLabel eventsStatus = makeLabel("", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR);
    private final JLabel bingoStatus = makeLabel("", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR);
    private final JPanel eventsPage = new JPanel(new BorderLayout());
    private final JPanel bingoPage = new JPanel(new BorderLayout());
    private List<ClanEvent> shownEvents; // null until the server has answered

    private final IntFunction<AsyncBufferedImage> itemIcons;
    private final Runnable onOpen;
    private final Function<ClanEvent.Task, String> onSubmit; // returns what to tell the player

    PatrynExilePanel(IntFunction<AsyncBufferedImage> itemIcons, Runnable onOpen, Function<ClanEvent.Task, String> onSubmit)
    {
        this.onSubmit = onSubmit;
        this.itemIcons = itemIcons;
        this.onOpen = onOpen;

        setLayout(new BorderLayout(0, 8));

        pages.setBackground(ColorScheme.DARK_GRAY_COLOR);
        pages.add(buildHome(), HOME);
        pages.add(buildTugOfWarPage(), "Tug of War");
        eventsPage.setBackground(ColorScheme.DARK_GRAY_COLOR);
        bingoPage.setBackground(ColorScheme.DARK_GRAY_COLOR);
        pages.add(eventsPage, "Events");
        pages.add(bingoPage, "Bingo");
        for (String name : new String[]{"Drops", "PBs", "Leaderboard", "Profile"})
        {
            pages.add(buildComingSoonPage(name), name);
        }

        add(buildHeader(), BorderLayout.NORTH);
        add(pages, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);
        showNotConnected();
    }

    // RuneLite calls this when the panel is opened
    @Override
    public void onActivate()
    {
        onOpen.run();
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
        header.add(connection);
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
        JLabel label = new JLabel();
        label.putClientProperty("html.disable", true); // show names from the server as plain text
        label.setText(text);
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

        home.add(makeTile("Tug of War", "Mock - Team A leads 5-4", ColorScheme.BRAND_ORANGE), BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(0, 2, 6, 6));
        grid.setBackground(ColorScheme.DARK_GRAY_COLOR);
        grid.add(makeTile("Events", eventsStatus));
        grid.add(makeTile("Bingo", bingoStatus));
        grid.add(makeTile("Drops", "Latest: Tbow", null));
        grid.add(makeTile("PBs", "Record: ToA 3p", null));
        grid.add(makeTile("Leaderboard", "You're #12", null));
        grid.add(makeTile("Profile", "Not linked", null));
        home.add(grid, BorderLayout.CENTER);

        return topAligned(home);
    }

    private JPanel makeTile(String name, String status, Color statusColor)
    {
        return makeTile(name, makeLabel(status, FontManager.getRunescapeSmallFont(),
                statusColor != null ? statusColor : ColorScheme.LIGHT_GRAY_COLOR));
    }

    private JPanel makeTile(String name, JLabel status)
    {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        panel.setBorder(new EmptyBorder(8, 8, 8, 8));
        panel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        panel.add(makeLabel(name, FontManager.getRunescapeBoldFont(), Color.WHITE));
        panel.add(status);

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

    // ---------- Live data from the server (call these on Swing's thread) ----------

    void showNotConnected()
    {
        shownEvents = null;
        connection.setText("Clan hub - not connected");
        showMessage("Not connected", "Turn on the clan server in settings");
    }

    // Keeps showing the last events if there are any, since the server may only be restarting
    void showServerOffline()
    {
        connection.setText("Clan hub - server offline");
        if (shownEvents == null)
        {
            showMessage("Server offline", "Can't reach the clan server");
        }
    }

    void showEvents(List<ClanEvent> events)
    {
        connection.setText("Clan hub - connected");
        if (events.equals(shownEvents))
        {
            return; // nothing new, so don't redraw a page someone is reading
        }
        shownEvents = events;

        eventsStatus.setText(events.isEmpty() ? "None running" : events.size() + " running");
        setContent(eventsPage, buildEventsPage(events));

        ClanEvent bingo = events.stream().filter(ClanEvent::isBingo).findFirst().orElse(null);
        bingoStatus.setText(bingo == null ? "None running" : "Live");
        bingoStatus.setForeground(bingo == null ? ColorScheme.LIGHT_GRAY_COLOR : ColorScheme.BRAND_ORANGE);
        setContent(bingoPage, bingo == null
                ? buildMessagePage("Bingo", "No bingo is running")
                : buildBingoPage(bingo));
    }

    private void showMessage(String tileText, String pageText)
    {
        eventsStatus.setText(tileText);
        bingoStatus.setText(tileText);
        bingoStatus.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        setContent(eventsPage, buildMessagePage("Events", pageText));
        setContent(bingoPage, buildMessagePage("Bingo", pageText));
    }

    private static void setContent(JPanel page, JPanel content)
    {
        page.removeAll();
        page.add(content, BorderLayout.NORTH);
        page.revalidate();
        page.repaint();
    }

    private JPanel buildEventsPage(List<ClanEvent> events)
    {
        if (events.isEmpty())
        {
            return buildMessagePage("Events", "Nothing is running right now");
        }

        JPanel page = buildEmptyPage("Events");
        for (ClanEvent event : events)
        {
            JPanel row = new JPanel(new DynamicGridLayout(0, 1, 0, 2));
            row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
            row.setBorder(new EmptyBorder(6, 8, 6, 8));
            row.add(makeLabel(event.getName(), FontManager.getRunescapeBoldFont(), Color.WHITE));
            row.add(makeLabel(endText(event), FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR));
            page.add(row);
        }
        return page;
    }

    private JPanel buildBingoPage(ClanEvent event)
    {
        JPanel page = buildEmptyPage("Bingo");
        page.add(makeLabel(event.getName(), FontManager.getRunescapeBoldFont(), ColorScheme.BRAND_ORANGE));
        page.add(makeLabel(endText(event), FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR));

        List<ClanEvent.Task> tasks = event.getTasks();
        int size = event.getSettings() == null ? 0 : event.getSettings().getBoardSize();
        if (size <= 0)
        {
            size = (int) Math.ceil(Math.sqrt(tasks.size()));
        }

        TileDetails details = new TileDetails(event.getMyTeamId());
        page.add(new BingoBoard(size, PANEL_WIDTH - 2 * BORDER_OFFSET, tasks, event.getMyTeamId(), itemIcons, details::show));
        page.add(details);

        if (event.getTeams() != null)
        {
            for (ClanEvent.Team team : event.getTeams())
            {
                page.add(buildTeamRow(team, tasks, event.getMyTeamId()));
            }
        }
        if (event.getMyTeamId() == null)
        {
            page.add(makeLabel("You're not on a team yet", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR));
        }
        return page;
    }

    // What the clicked tile needs, with a button for tasks the plugin can't detect
    private class TileDetails extends JPanel
    {
        private final Integer myTeamId;
        private final JLabel title = makeLabel("Click a tile for details", FontManager.getRunescapeSmallFont(), Color.WHITE);
        private final JLabel status = makeLabel(" ", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR);
        private final JLabel hint = makeLabel("XP counts after you log out", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR);
        private final JButton submit = new JButton("Submit screenshot");
        private ClanEvent.Task task;

        TileDetails(Integer myTeamId)
        {
            this.myTeamId = myTeamId;
            setLayout(new DynamicGridLayout(0, 1, 0, 2));
            setBackground(ColorScheme.DARK_GRAY_COLOR);

            submit.setFocusable(false); // keep the keyboard on the game
            submit.setVisible(false);
            hint.setVisible(false);
            submit.addActionListener(e ->
            {
                submit.setEnabled(false); // until the page is redrawn or a tile is clicked
                status.setText(onSubmit.apply(task));
            });

            add(title);
            add(status);
            add(hint);
            add(submit);
        }

        void show(ClanEvent.Task clicked)
        {
            task = clicked;
            title.setText(BingoBoard.title(task));
            status.setText(BingoBoard.status(task, myTeamId));
            hint.setVisible(task.isXp() && task.isNeededBy(myTeamId) && !task.isWaitingFor(myTeamId));
            submit.setEnabled(true);
            submit.setVisible(task.isManual() && task.isNeededBy(myTeamId));
        }
    }

    private JPanel buildTeamRow(ClanEvent.Team team, List<ClanEvent.Task> tasks, Integer myTeamId)
    {
        boolean mine = myTeamId != null && myTeamId == team.getId();
        int score = tasks.stream().filter(task -> task.isDoneBy(team.getId())).mapToInt(ClanEvent.Task::getPoints).sum();
        Color color = mine ? ColorScheme.BRAND_ORANGE : Color.WHITE;

        JPanel row = new JPanel(new BorderLayout());
        row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        row.setBorder(new EmptyBorder(4, 8, 4, 8));
        row.add(makeLabel(team.getName() + (mine ? " (you)" : ""), FontManager.getRunescapeSmallFont(), color), BorderLayout.CENTER);
        row.add(makeLabel(BingoBoard.points(score), FontManager.getRunescapeSmallFont(), color), BorderLayout.EAST);
        return row;
    }

    // Shown in the player's own time zone
    private static String endText(ClanEvent event)
    {
        try
        {
            return "Ends " + END_TIME.format(Instant.parse(event.getEndsAt()).atZone(ZoneId.systemDefault()));
        }
        catch (DateTimeException | NullPointerException e)
        {
            return "End time unknown";
        }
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
        return topAligned(buildMessagePage(name, "Coming soon"));
    }

    private JPanel buildMessagePage(String name, String message)
    {
        JPanel page = buildEmptyPage(name);
        page.add(makeLabel(message, FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR));
        return page;
    }

    private JPanel buildEmptyPage(String name)
    {
        JPanel page = new JPanel(new DynamicGridLayout(0, 1, 0, 6));
        page.setBackground(ColorScheme.DARK_GRAY_COLOR);
        page.add(buildPageHeader(name));
        return page;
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