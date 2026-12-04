package dev.infernalwastes;

/** Fixed coordinates and sizes used by the generator and the structure builder. */
public final class Consts {
    private Consts() {}

    public static final int LAVA_LEVEL = 58;

    /** Arrival platform (the "stone platform surrounded by lava"). */
    public static final int ARRIVAL_X = 0, ARRIVAL_Y = 62, ARRIVAL_Z = -210;

    /** Floor level of the Throne of the Damned hall (centered on 0,0). */
    public static final int THRONE_Y = 66;
    public static final int HALL_MIN_X = -24, HALL_MAX_X = 24, HALL_MIN_Z = -30, HALL_MAX_Z = 22;

    /** The four offering altars (x, z) in the throne room: core, shard, heart, cinder. */
    public static final int[][] PEDESTALS = {{-9, -16}, {-3, -16}, {3, -16}, {9, -16}};

    /** Hidden passages in the hall's east/west walls (x of the wall, z). */
    public static final int[][] PASSAGES = {{25, -8}, {25, 8}, {-25, -8}, {-25, 8}};

    /** Sealed chamber behind the throne. */
    public static final int DOOR_Z = -31;
    public static final int CHAMBER_CHEST_Z = -35;

    /** The original exit portal (only the Crown's wearer can use it). */
    public static final int PORTAL_Z = 18;
}
