package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.Topic;
import com.silencedc.mantahcorp.network.TabletPayloads;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Knows which players have a tablet open and on which page. A page is sent when opened and then only
 * after its data changed, at most twice a second. Closed tablets cost nothing.
 */
public final class TabletHub {
    static final int MIN_UPDATE_INTERVAL = 10;

    private static final class Session {
        final TabletSection section;
        int sentRevision;
        long sentAt;

        Session(TabletSection section) {
            this.section = section;
        }
    }

    private final Facility facility;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public TabletHub(Facility facility) {
        this.facility = facility;
    }

    /** Opens a page, or switches to it. */
    public void view(ServerPlayer player, TabletSection section) {
        if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
            return;
        }
        Session session = new Session(section);
        sessions.put(player.getUUID(), session);
        send(player, session, facility.now());
    }

    public void close(UUID playerId) {
        sessions.remove(playerId);
    }

    public int openTablets() {
        return sessions.size();
    }

    public void tick(long now) {
        for (Iterator<Map.Entry<UUID, Session>> it = sessions.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Session> entry = it.next();
            Session session = entry.getValue();
            if (now - session.sentAt < MIN_UPDATE_INTERVAL || session.sentRevision == revision(session.section)) {
                continue;
            }
            ServerPlayer player = facility.server().getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                it.remove();
            } else if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
                it.remove();
                PacketDistributor.sendToPlayer(player, TabletPayloads.CloseTablet.INSTANCE);
            } else {
                send(player, session, now);
            }
        }
    }

    /** Applies a button press. The client is never trusted: access is checked here, every time. */
    public void perform(ServerPlayer player, TabletAction action, UUID target) {
        if (!facility.accessOf(player).allows(action.required())) {
            return;
        }
        switch (action) {
            case AUTHORIZE_RESPONSE -> facility.security().authorize(target);
            case STAND_DOWN -> facility.security().standDown(target);
            case TOGGLE_AUTOMATIC_RESPONSE -> facility.setAutomaticResponse(
                    !facility.security().automaticResponse(), player.getGameProfile().getName());
            default -> facility.order(target, action.order(), player.getUUID());
        }
    }

    private void send(ServerPlayer player, Session session, long now) {
        session.sentAt = now;
        session.sentRevision = revision(session.section);
        PacketDistributor.sendToPlayer(player, new TabletPayloads.ShowView(
                TabletViews.build(facility, session.section, facility.accessOf(player))));
    }

    private int revision(TabletSection section) {
        int sum = 0;
        for (Topic topic : section.topics()) {
            sum += facility.data().revision(topic);
        }
        return sum;
    }
}
