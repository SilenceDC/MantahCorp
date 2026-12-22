package com.silencedc.mantahcorp.security;

/** Notified after the network's state has changed. */
public interface SecurityListener {
    void incidentOpened(Incident incident);

    void incidentStateChanged(Incident incident);

    void incidentClosed(Incident incident);

    void unitAssigned(Incident incident, SecurityUnit unit);

    void unitReleased(Incident incident, SecurityUnit unit, ReleaseReason reason);

    /** Called once each time an incident goes from fully staffed (or new) to short of units. */
    void backupRequested(Incident incident);

    /** Called once each time a sleeping dinosaur waits and no transporter is available. */
    default void transporterMissing(Incident incident) {}

    /** What the incident needs has changed. */
    default void needsChanged(Incident incident) {}
}
