package com.soundmimic.client;

import java.util.List;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** A paged list of the sound files of one target. A star marks files already dubbed. */
public class SoundListScreen extends Screen {
    private final List<SoundCatalog.Entry> entries;
    private int page;
    private int pages = 1;

    public SoundListScreen(Text name, List<SoundCatalog.Entry> entries) {
        super(name);
        this.entries = entries;
    }

    @Override
    public boolean shouldPause() {
        return true;
    }

    @Override
    protected void init() {
        int w = Math.min(320, width - 20);
        int x = (width - w) / 2;
        int rows = Math.max(1, (height - 60) / 22);
        pages = Math.max(1, (entries.size() + rows - 1) / rows);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < rows && page * rows + i < entries.size(); i++) {
            SoundCatalog.Entry entry = entries.get(page * rows + i);
            String mark = ClipBank.dubbed(entry.file()) != null ? "* " : "";
            addDrawableChild(ButtonWidget.builder(Text.literal(mark + entry.label()),
                    b -> client.setScreen(new DubScreen(this, entry, entries)))
                .dimensions(x, 24 + i * 22, w, 20).build());
        }
        int third = (w - 8) / 3;
        addDrawableChild(ButtonWidget.builder(Text.literal("< Prev"), b -> turn(-1))
            .dimensions(x, height - 28, third, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Close"), b -> close())
            .dimensions(x + third + 4, height - 28, third, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Next >"), b -> turn(1))
            .dimensions(x + 2 * (third + 4), height - 28, third, 20).build());
    }

    private void turn(int step) {
        page = Math.floorMod(page + step, pages);
        clearAndInit();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer,
            Text.literal(title.getString() + "  (" + (page + 1) + "/" + pages + ")"), width / 2, 8, 0xFFFFFFFF);
    }
}
