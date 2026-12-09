enum Direction {
    NORTH,
    SOUTH;

    Direction opposite() {
        return this == NORTH ? SOUTH : NORTH;
    }
}
