package example;

/** Each barrier describes what both clients must observe before the server acts again. */
enum LiveStage {
    JOIN, SNAPSHOT, REJOIN, DELTA, PLACED, HARVESTED, OUTBOUND, RETURN_FLIGHT, FLOOR, ASCENT, TOP, NO_SKY, RETURNED, DONE, STOPPED;

    static final int FAR = -8;
    static final double FAR_X = FAR*16+8.5, HOME_X = 6.5;
    boolean flight() { return this==OUTBOUND || this==RETURN_FLIGHT; }
    int column(String name) { return this==OUTBOUND && name.equals("GridOne") ? FAR : 0; }

    LiveStage next() { return values()[ordinal()+1]; }

    String file() { return "stage-"+name(); }
}
