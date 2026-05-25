package dev.blonks.encounter;

import lombok.Data;

@Data
public class EncounterStats {
    private final Encounter encounter;
	private final int ticksMoving;
	private final boolean touchedLand;
}
