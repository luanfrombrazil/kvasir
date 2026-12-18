package io.github.luanfrombrazil.secondbrain.property;

import java.util.HashMap;
import java.util.Map;

/**
 * The state of a card: one of the track's state options.
 * A card blocked automatically remembers the option it had before, to get it back.
 */
public final class StateProperty implements Property {

    public static final String KIND = "state";

    private String optionId;
    private String previousOptionId;
    /** The day it became done, kept while it stays done (17/12/2026); null otherwise or from before. */
    private java.time.LocalDate doneOn;

    public StateProperty(String optionId) {
        this.optionId = optionId;
    }

    static StateProperty fromData(Map<String, Object> data) {
        StateProperty state = new StateProperty((String) data.get("option"));
        state.previousOptionId = (String) data.get("previous");
        if (data.get("doneOn") instanceof String day) {
            try {
                state.doneOn = java.time.LocalDate.parse(day);
            } catch (java.time.format.DateTimeParseException ignored) {
                // a day written by hand that is not a day: as if it had none
            }
        }
        return state;
    }

    public String optionId() {
        return optionId;
    }

    public void setOptionId(String optionId) {
        this.optionId = optionId;
    }

    public String previousOptionId() {
        return previousOptionId;
    }

    public void setPreviousOptionId(String previousOptionId) {
        this.previousOptionId = previousOptionId;
    }

    public java.time.LocalDate doneOn() {
        return doneOn;
    }

    public void setDoneOn(java.time.LocalDate doneOn) {
        this.doneOn = doneOn;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public Map<String, Object> toData() {
        Map<String, Object> data = new HashMap<>();
        data.put("option", optionId);
        if (previousOptionId != null) {
            data.put("previous", previousOptionId);
        }
        if (doneOn != null) {
            data.put("doneOn", doneOn.toString());
        }
        return data;
    }
}
