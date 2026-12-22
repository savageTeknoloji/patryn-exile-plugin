package com.patrynexile;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

class CodewordOverlay extends OverlayPanel
{
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final PatrynExileConfig config;

    @Inject
    private CodewordOverlay(PatrynExileConfig config)
    {
        this.config = config;
        setPosition(OverlayPosition.TOP_LEFT);
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        String codeword = config.codeword().trim();
        if (!config.showCodeword() || codeword.isEmpty())
        {
            return null; // nothing to draw
        }

        panelComponent.getChildren().add(TitleComponent.builder()
                .text("Patryn Exile")
                .color(Color.ORANGE)
                .build());

        panelComponent.getChildren().add(LineComponent.builder()
                .left("Codeword:")
                .right(codeword)
                .rightColor(Color.GREEN)
                .build());

        panelComponent.getChildren().add(LineComponent.builder()
                .left(LocalDateTime.now().format(STAMP))
                .build());

        return super.render(graphics);
    }
}