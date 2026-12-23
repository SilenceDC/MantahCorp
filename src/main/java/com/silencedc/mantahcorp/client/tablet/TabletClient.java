package com.silencedc.mantahcorp.client.tablet;

import com.silencedc.mantahcorp.tablet.TabletSection;
import com.silencedc.mantahcorp.tablet.TabletView;
import net.minecraft.client.Minecraft;

/** Entry points for tablet messages from the server. */
public final class TabletClient {
    public static void open(TabletSection section) {
        Minecraft.getInstance().setScreen(new TabletScreen(section));
    }

    public static void close() {
        if (Minecraft.getInstance().screen instanceof TabletScreen screen) {
            screen.onClose();
        }
    }

    public static void show(TabletView view) {
        if (Minecraft.getInstance().screen instanceof TabletScreen screen) {
            screen.show(view);
        }
    }

    private TabletClient() {}
}
