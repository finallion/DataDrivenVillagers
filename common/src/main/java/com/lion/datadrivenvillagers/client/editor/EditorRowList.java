package com.lion.datadrivenvillagers.client.editor;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;

public final class EditorRowList extends ContainerObjectSelectionList<EditorRowList.Row> {

    private final int rowGutter;

    public EditorRowList(Minecraft client, int width, int height, int y, int itemHeight, int rowGutter) {
        super(client, width, height, y, itemHeight);
        this.rowGutter = rowGutter;
    }

    /// Leaves room on the right for the scrollbar vanilla draws for this list.
    @Override
    public int getRowWidth() {
        return getWidth() - rowGutter;
    }

    /// Vanilla's default sits past this list's own right edge; this keeps the bar inside it.
    @Override
    protected int scrollBarX() {
        return getRight() - 6;
    }

    /// `addEntry` itself is protected; the screen that fills this list is not a subclass of it.
    public void addRow(Row row) {
        addEntry(row);
    }

    /// `getRowTop` itself is protected; the screen checking row visibility is not a subclass of it.
    public int rowTop(int index) {
        return getRowTop(index);
    }

    /// Vanilla keeps a field focused after it scrolls out of view; this drops focus so it stops eating keys.
    @Override
    public void setScrollAmount(double amount) {
        super.setScrollAmount(amount);
        Row focused = getFocused();
        int index = focused == null ? -1 : children().indexOf(focused);
        if (index >= 0 && (getRowBottom(index) < getY() || getRowTop(index) > getBottom())) {
            clearFieldFocus();
        }
    }

    /// Vanilla does not clear a field inside the list when focus moves to a widget outside it.
    public void clearFieldFocus() {
        Row focused = getFocused();
        if (focused != null) {
            focused.setFocused(null);
        }
        setFocused(null);
    }

    /// The list places both widgets again on every render, so scrolling needs no extra code.
    public static final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final AbstractWidget label;
        private final AbstractWidget field;
        private final List<AbstractWidget> children;

        public Row(AbstractWidget label, AbstractWidget field) {
            this.label = label;
            this.field = field;
            this.children = List.of(label, field);
        }

        public AbstractWidget field() {
            return field;
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return children;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return children;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor context, int mouseX, int mouseY, boolean hovered, float tickDelta) {
            label.setPosition(getContentX(), getContentY());
            field.setPosition(getContentX() + label.getWidth(), getContentY());
            label.extractRenderState(context, mouseX, mouseY, tickDelta);
            field.extractRenderState(context, mouseX, mouseY, tickDelta);
        }
    }
}
