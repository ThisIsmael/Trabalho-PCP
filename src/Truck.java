final class Truck extends Vehicle implements Runnable {
    private final Bridge bridge;
    private final Clock clock;

    Truck(int id, Direction direction, double arriveTime, double crossTime, Bridge bridge, Clock clock) {
        super(id, direction, arriveTime, crossTime);
        this.bridge = bridge;
        this.clock = clock;
    }

    @Override
    String typeName() {
        return "Caminhao";
    }

    @Override
    public void run() {
        try {
            clock.sleepUntil(arriveTime);
            bridge.enter(this);
            clock.sleep(bridge.crossingTime(this, crossTime));
            bridge.exit(this);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
