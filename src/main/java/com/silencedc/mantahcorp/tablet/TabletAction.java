package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;

public enum TabletAction {
    AUTHORIZE_RESPONSE(AccessLevel.SECURITY),
    STAND_DOWN(AccessLevel.SECURITY),
    TOGGLE_AUTOMATIC_RESPONSE(AccessLevel.ADMIN);

    private final AccessLevel required;

    TabletAction(AccessLevel required) {
        this.required = required;
    }

    public AccessLevel required() {
        return required;
    }
}
