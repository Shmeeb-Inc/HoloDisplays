package dev.furq.holodisplays.api;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Turns display text into a Component for one viewer: formatting tags and placeholders.
 * Takes the place of Text Placeholder API, which has no NeoForge build. Another mod installs one with
 * {@link HoloDisplaysAPI#setPlaceholderParser(PlaceholderParser)}; animations are resolved before the parser runs.
 */
public interface PlaceholderParser {

    /**
     * Used until another mod installs a parser: shows the text as written.
     */
    PlaceholderParser PLAIN = new PlaceholderParser() {
        @Override
        public Component parse(String text, ServerPlayer viewer) {
            return Component.literal(text);
        }

        @Override
        public boolean isDynamic(String text) {
            return false;
        }
    };

    /**
     * Formats the text and resolves its placeholders for this viewer.
     *
     * @param text   The display text, lines joined with newlines
     * @param viewer The player the text is sent to
     * @return The component to show
     */
    Component parse(String text, ServerPlayer viewer);

    /**
     * Whether the text holds placeholders, so it is parsed again every hologram update interval.
     *
     * @param text The display text
     * @return True if the text can change between updates
     */
    boolean isDynamic(String text);
}
