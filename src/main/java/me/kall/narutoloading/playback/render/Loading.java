package me.kall.narutoloading.playback.render;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.nio.ByteBuffer;

public final class Loading {
    private int width;
    private int height;

    private @Nullable ByteBuffer buffer;

    public @NotNull ByteBuffer get(int width, int height) {
        if (this.width == width && this.height == height && this.buffer != null) return this.buffer.rewind();

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
        genImage(width, height, image);

        ByteBuffer buffer = toYuv(width, height, image);

        image.flush();
        this.buffer = buffer;
        this.width = width;
        this.height = height;
        return buffer;
    }

    public static @NotNull ByteBuffer text(int width, int height, @NotNull String title, @NotNull String subtitle) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(Color.WHITE);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        Font titleFont = fitFont(graphics, title, width, Math.max(14, height / 5), height / 5);
        graphics.setFont(titleFont);
        FontMetrics titleMetrics = graphics.getFontMetrics();
        int titleY = height / 2 - 2;
        graphics.drawString(title, (width - titleMetrics.stringWidth(title)) / 2, titleY);

        Font subtitleFont = fitFont(graphics, subtitle, width, Math.max(11, height / 10), height / 8);
        graphics.setFont(subtitleFont);
        FontMetrics subtitleMetrics = graphics.getFontMetrics();
        int subtitleY = titleY + Math.max(subtitleMetrics.getHeight(), height / 8);
        graphics.drawString(subtitle, (width - subtitleMetrics.stringWidth(subtitle)) / 2, Math.min(height - 4, subtitleY));

        graphics.dispose();
        ByteBuffer buffer = toYuv(width, height, image);
        image.flush();
        return buffer;
    }

    private static @NotNull Font fitFont(@NotNull Graphics2D graphics, @NotNull String text, int width, int preferred, int minimum) {
        int fontSize = Math.max(minimum, preferred);
        Font font = new Font(Font.SANS_SERIF, Font.PLAIN, fontSize);
        FontMetrics metrics = graphics.getFontMetrics(font);

        while (metrics.stringWidth(text) > width * 0.9D && fontSize > 10) {
            fontSize--;
            font = new Font(Font.SANS_SERIF, Font.PLAIN, fontSize);
            metrics = graphics.getFontMetrics(font);
        }

        return font;
    }

    private static @NotNull ByteBuffer toYuv(int width, int height, @NotNull BufferedImage image) {
        int ySize = width * height;
        int uvSize = (width / 2) * (height / 2);
        int total = ySize + 2 * uvSize;

        ByteBuffer buffer = ByteBuffer.allocateDirect(total);
        byte[] gray = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        buffer.put(gray, 0, ySize);
        for (int i = 0; i < 2 * uvSize; i++) buffer.put((byte) 128);
        buffer.flip();
        return buffer;
    }

    public static void genImage(int width, int height, @NotNull BufferedImage image) {
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(Color.WHITE);

        int fontSize = Math.max(12, height / 6);
        Font font = new Font(Font.SANS_SERIF, Font.PLAIN, fontSize);
        graphics.setFont(font);
        FontMetrics metrics = graphics.getFontMetrics();
        String text = "Loading...";
        int textWidth = metrics.stringWidth(text);
        while (textWidth > width * 0.9 && fontSize > 10) {
            fontSize--;
            font = new Font(Font.SANS_SERIF, Font.PLAIN, fontSize);
            graphics.setFont(font);
            metrics = graphics.getFontMetrics();
            textWidth = metrics.stringWidth(text);
        }

        int textHeight = metrics.getHeight();
        int x = (width - textWidth) / 2;
        int y = (height - textHeight) / 2 + metrics.getAscent();
        graphics.drawString(text, x, y);
        graphics.dispose();
    }
}